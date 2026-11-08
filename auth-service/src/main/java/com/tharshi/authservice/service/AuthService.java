package com.tharshi.authservice.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.nimbusds.jwt.JWTClaimsSet;
import com.tharshi.authservice.dto.AdminStatsResponse;
import com.tharshi.authservice.dto.SignInRequest;
import com.tharshi.authservice.dto.SignInResponse;
import com.tharshi.authservice.exception.ApiException;
import com.tharshi.authservice.model.User;
import com.tharshi.authservice.repo.UserRepo;

/**
 * Service layer: the sign-in rules.
 * There is no signup page, so the first sign-in with an email creates the account.
 * Every later sign-in with that email must use the same password.
 */
@Service
public class AuthService {

    /** BCrypt only reads the first 72 bytes of a password. */
    private static final int MAX_PASSWORD_BYTES = 72;

    /**
     * Demo admin login. It's shown on the sign-in page, so anyone can use it.
     * The admin panel shows totals only for that reason, and changing questions
     * also needs the super password, which voting-service checks.
     */
    private static final String ADMIN_EMAIL = "admin@gmail.com";
    private static final String ADMIN_PASSWORD = "admin123";

    private static final String BEARER = "Bearer ";

    private final UserRepo userRepo;
    private final JwtService jwtService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(UserRepo userRepo, JwtService jwtService) {
        this.userRepo = userRepo;
        this.jwtService = jwtService;
    }

    public SignInResponse signIn(SignInRequest request) {
        // Me@Mail.com and me@mail.com must count as the same person.
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String password = request.password();

        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That password is too long.");
        }

        // Checked before the database, so nobody can register the admin email as a normal account.
        if (ADMIN_EMAIL.equals(email)) {
            return signInAdmin(password);
        }

        Optional<User> existing = userRepo.findByEmail(email);
        if (existing.isPresent()) {
            return signInExisting(existing.get(), password);
        }

        try {
            User user = new User(email, passwordEncoder.encode(password));
            userRepo.saveAndFlush(user);
            return response(user, true);
        } catch (DataIntegrityViolationException alreadyCreated) {
            // Two first sign-ins arrived together. The unique email rule let only one
            // through, so this request has to pass the normal password check instead.
            User user = userRepo.findByEmail(email).orElseThrow(() -> alreadyCreated);
            return signInExisting(user, password);
        }
    }

    public AdminStatsResponse adminStats(String authorization) {
        String token = authorization != null && authorization.startsWith(BEARER)
                ? authorization.substring(BEARER.length())
                : "";
        JWTClaimsSet claims = jwtService.verifiedClaims(token)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please sign in again."));
        if (!jwtService.isAdmin(claims)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the admin can see this.");
        }
        // A row can exist if this email signed up before the admin login was added.
        return new AdminStatsResponse(userRepo.countByEmailNot(ADMIN_EMAIL));
    }

    private SignInResponse signInAdmin(String password) {
        if (!ADMIN_PASSWORD.equals(password)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong password for this email.");
        }
        return new SignInResponse(jwtService.createAdminToken(ADMIN_EMAIL), ADMIN_EMAIL, false, true);
    }

    private SignInResponse signInExisting(User user, String password) {
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Wrong password for this email.");
        }
        return response(user, false);
    }

    private SignInResponse response(User user, boolean newAccount) {
        return new SignInResponse(jwtService.createToken(user), user.getEmail(), newAccount, false);
    }
}
