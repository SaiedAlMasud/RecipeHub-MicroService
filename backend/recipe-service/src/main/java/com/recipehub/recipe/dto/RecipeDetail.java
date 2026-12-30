package com.recipehub.recipe.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.recipehub.recipe.entity.Difficulty;
import com.recipehub.recipe.entity.RecipeStatus;

public record RecipeDetail(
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
        Instant updatedAt,
        String cookTip,
        List<IngredientResponse> ingredients,
        List<StepResponse> steps,
        Instant createdAt) {
}
