package com.recipehub.auth.token;

import java.time.Instant;

public record IssuedRefreshToken(String rawToken, Instant expiresAt) {

    @Override
    public String toString() {
        return "IssuedRefreshToken[expiresAt=" + expiresAt + "]";
    }
}
