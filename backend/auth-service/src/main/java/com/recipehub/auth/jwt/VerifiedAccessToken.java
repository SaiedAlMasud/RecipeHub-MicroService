package com.recipehub.auth.jwt;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.recipehub.auth.user.Role;

public record VerifiedAccessToken(UUID subject, Set<Role> roles, Instant expiresAt) {

    public VerifiedAccessToken {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(roles, "roles");
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("Verified token must contain at least one role");
        }
        roles = Collections.unmodifiableSet(EnumSet.copyOf(roles));
        Objects.requireNonNull(expiresAt, "expiresAt");
    }
}
