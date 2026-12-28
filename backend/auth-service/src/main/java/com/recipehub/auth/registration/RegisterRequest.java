package com.recipehub.auth.registration;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 2, max = 100, message = "must be between 2 and 100 characters")
        String displayName,
        @NotBlank(message = "must not be blank")
        @Size(max = 320, message = "must be at most 320 characters")
        @Email(message = "must be a valid email address")
        String email,
        @ValidPassword
        String password,
        @Size(max = 2048, message = "must be at most 2048 characters")
        @ValidAvatarUrl
        String avatarUrl) {

    public RegisterRequest {
        displayName = displayName == null ? null : displayName.trim();
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        avatarUrl = avatarUrl == null ? null : avatarUrl.trim();
    }
}
