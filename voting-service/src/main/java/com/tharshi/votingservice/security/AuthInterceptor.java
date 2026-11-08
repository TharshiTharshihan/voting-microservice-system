package com.tharshi.votingservice.security;

import com.tharshi.votingservice.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/** Runs before every controller method. Requests without a valid token stop here with a 401. */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String VOTER_EMAIL = "voterEmail";
    public static final String IS_ADMIN = "isAdmin";
    private static final String BEARER = "Bearer ";

    private final TokenService tokenService;

    public AuthInterceptor(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // Browsers send this CORS check without the token, before the real request.
        if (CorsUtils.isPreFlightRequest(request)) {
            return true;
        }

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        TokenUser user = header != null && header.startsWith(BEARER)
                ? tokenService.verifiedUser(header.substring(BEARER.length())).orElse(null)
                : null;
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please sign in again.");
        }

        request.setAttribute(VOTER_EMAIL, user.email());
        request.setAttribute(IS_ADMIN, user.admin());
        return true;
    }
}
