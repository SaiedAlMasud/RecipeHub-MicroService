package com.recipehub.auth.profile;

import com.recipehub.auth.registration.ValidPassword;

import jakarta.validation.constraints.NotBlank;

public record PasswordChangeRequest(
        @NotBlank(message = "must not be blank")
        String currentPassword,
        @ValidPassword
        String newPassword) {
}
