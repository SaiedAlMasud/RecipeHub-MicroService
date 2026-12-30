package com.recipehub.recipe.dto;

import java.time.Instant;
import java.util.UUID;

import com.recipehub.recipe.entity.Difficulty;
import com.recipehub.recipe.entity.RecipeStatus;

public record RecipeSummary(
        UUID id,
        String title,
        String description,
        CategoryRef category,
        Difficulty difficulty,
        int prepMinutes,
        int cookMinutes,
        int totalMinutes,
        int servings,
        String imageUrl,
        RecipeStatus status,
        AuthorSummary author,
        int favoriteCount,
        Instant publishedAt,
        Instant updatedAt) {
}
