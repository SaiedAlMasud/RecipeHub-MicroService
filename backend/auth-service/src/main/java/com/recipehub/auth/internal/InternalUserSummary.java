package com.recipehub.auth.internal;

import java.util.UUID;

public record InternalUserSummary(UUID id, String displayName, String avatarUrl) {
}
