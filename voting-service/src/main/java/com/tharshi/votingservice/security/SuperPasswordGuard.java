package com.tharshi.votingservice.security;

import com.tharshi.votingservice.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;

/**
 * Checks the super password needed to add, edit or delete questions.
 * The admin login is public, so this password is what actually protects the questions.
 * After 5 wrong tries in a row, every try is refused for 10 minutes, to stop guessing.
 */
@Component
public class SuperPasswordGuard {

    private static final int MAX_WRONG_TRIES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(10);

    private final byte[] superPassword;
    private int wrongTries;
    private Instant lockedUntil = Instant.MIN;

    public SuperPasswordGuard(@Value("${app.admin.super-password}") String superPassword) {
        this.superPassword = superPassword.getBytes(StandardCharsets.UTF_8);
    }

    public synchronized void check(String given) {
        Instant now = Instant.now();
        if (now.isBefore(lockedUntil)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many wrong super passwords. Wait 10 minutes and try again.");
        }

        // isEqual takes the same time whether the first or last character is wrong.
        boolean correct = given != null
                && MessageDigest.isEqual(superPassword, given.getBytes(StandardCharsets.UTF_8));
        if (correct) {
            wrongTries = 0;
            return;
        }

        wrongTries++;
        if (wrongTries >= MAX_WRONG_TRIES) {
            wrongTries = 0;
            lockedUntil = now.plus(LOCK_TIME);
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Wrong super password.");
    }
}
