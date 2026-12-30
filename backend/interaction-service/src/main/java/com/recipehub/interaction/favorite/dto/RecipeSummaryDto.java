package com.recipehub.interaction.favorite.dto;

import java.time.Instant;
import java.util.UUID;

public record RecipeSummaryDto(
        UUID id,
        String title,
        String description,
        CategoryDto category,
        String difficulty,
        int prepMinutes,
        int cookMinutes,
        int totalMinutes,
        int servings,
        String imageUrl,
        String status,
        AuthorDto author,
        int favoriteCount,
        Instant publishedAt,
        Instant updatedAt) {
}
