package com.tharshi.votingservice.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Date;
import java.util.Optional;

/** Checks tokens from auth-service, using the JWT_SECRET both services share. */
@Service
public class TokenService {

    private final MACVerifier verifier;

    public TokenService(@Value("${app.jwt.secret}") String secret) throws JOSEException {
        this.verifier = new MACVerifier(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** Returns who the token belongs to, or empty if it's forged, expired or malformed. */
    public Optional<TokenUser> verifiedUser(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expiry = claims.getExpirationTime();
            if (expiry == null || !expiry.after(new Date())
                    || !"auth-service".equals(claims.getIssuer())
                    || claims.getSubject() == null) {
                return Optional.empty();
            }
            return Optional.of(new TokenUser(claims.getSubject(), "admin".equals(claims.getClaim("role"))));
        } catch (ParseException | JOSEException e) {
            return Optional.empty();
        }
    }
}
