package com.recipehub.auth.registration;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String email,
        String displayName,
        String avatarUrl,
        List<String> roles,
        Instant createdAt) {
}
