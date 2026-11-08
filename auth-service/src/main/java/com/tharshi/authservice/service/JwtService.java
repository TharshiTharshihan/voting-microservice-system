package com.tharshi.authservice.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.tharshi.authservice.model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Creates the signed token the browser sends to voting-service.
 * voting-service trusts the email inside because only a holder of JWT_SECRET can sign it.
 */
@Service
public class JwtService {

    private static final String ISSUER = "auth-service";
    private static final String ROLE_CLAIM = "role";
    private static final String ADMIN_ROLE = "admin";

    private final MACSigner signer;
    private final MACVerifier verifier;
    private final Duration expiry;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiry-minutes}") long expiryMinutes) throws JOSEException {
        // Throws at startup if the secret is shorter than 32 bytes.
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.signer = new MACSigner(secretBytes);
        this.verifier = new MACVerifier(secretBytes);
        this.expiry = Duration.ofMinutes(expiryMinutes);
    }

    public String createToken(User user) {
        return sign(builder(user.getEmail()));
    }

    public String createAdminToken(String email) {
        return sign(builder(email).claim(ROLE_CLAIM, ADMIN_ROLE));
    }

    /** Returns the token's claims, or empty if it's forged, expired or malformed. */
    public Optional<JWTClaimsSet> verifiedClaims(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expiresAt = claims.getExpirationTime();
            if (expiresAt == null || !expiresAt.after(new Date()) || !ISSUER.equals(claims.getIssuer())) {
                return Optional.empty();
            }
            return Optional.of(claims);
        } catch (ParseException | JOSEException e) {
            return Optional.empty();
        }
    }

    public boolean isAdmin(JWTClaimsSet claims) {
        return ADMIN_ROLE.equals(claims.getClaim(ROLE_CLAIM));
    }

    private JWTClaimsSet.Builder builder(String email) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(email)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(expiry)));
    }

    private String sign(JWTClaimsSet.Builder claims) {
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
        try {
            token.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not sign the token", e);
        }
        return token.serialize();
    }
}
