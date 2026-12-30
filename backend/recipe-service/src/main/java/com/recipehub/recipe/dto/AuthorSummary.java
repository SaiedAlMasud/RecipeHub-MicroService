package com.recipehub.recipe.dto;

import java.util.UUID;

public record AuthorSummary(UUID id, String displayName, String avatarUrl) {
}
