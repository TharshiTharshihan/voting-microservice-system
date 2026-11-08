package com.tharshi.authservice.dto;

/** newAccount is true when this sign-in was the first one for the email. */
public record SignInResponse(String token, String email, boolean newAccount, boolean admin) {
}
