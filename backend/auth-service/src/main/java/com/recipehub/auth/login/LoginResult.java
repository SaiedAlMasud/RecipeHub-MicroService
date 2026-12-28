package com.recipehub.auth.login;

import com.recipehub.auth.registration.AuthResponse;

public record LoginResult(
        AuthResponse response,
        String refreshToken,
        long refreshCookieMaxAgeSeconds) {

    @Override
    public String toString() {
        return "LoginResult[user=" + response.user().id() + "]";
    }
}
