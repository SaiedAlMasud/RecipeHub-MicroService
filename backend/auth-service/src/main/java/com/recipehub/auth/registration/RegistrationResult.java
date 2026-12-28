package com.recipehub.auth.registration;

public record RegistrationResult(
        AuthResponse response,
        String refreshToken,
        long refreshCookieMaxAgeSeconds) {

    @Override
    public String toString() {
        return "RegistrationResult[user=" + response.user().id() + "]";
    }
}
