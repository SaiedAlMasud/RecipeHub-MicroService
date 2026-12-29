package com.recipehub.auth.token;

import java.time.Instant;
import java.util.UUID;

public record IssuedRefreshToken(UUID tokenId, String rawToken, Instant expiresAt) {

    @Override
    public String toString() {
        return "IssuedRefreshToken[tokenId=" + tokenId + ", expiresAt=" + expiresAt + "]";
    }
}
