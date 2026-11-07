package com.tharshi.authservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignInRequest(
        @NotBlank(message = "Enter your email address.")
        @Email(message = "That doesn't look like a valid email address.")
        @Size(max = 254, message = "That email address is too long.")
        String email,

        @NotBlank(message = "Enter your password.")
        @Size(min = 8, max = 72, message = "Passwords must be 8 to 72 characters long.")
        String password) {
}
