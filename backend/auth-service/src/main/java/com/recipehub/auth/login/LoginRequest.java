package com.recipehub.auth.login;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 320, message = "must be at most 320 characters")
        @Email(message = "must be a valid email address")
        String email,
        @NotBlank(message = "must not be blank")
        String password) {

    public LoginRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
