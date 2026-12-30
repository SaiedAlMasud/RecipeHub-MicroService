package com.recipehub.recipe.repository;

import java.util.List;
import java.util.UUID;

import com.recipehub.recipe.entity.Difficulty;
import com.recipehub.recipe.entity.RecipeStatus;

public record RecipeSearchCriteria(
        String q,
        List<UUID> categoryIds,
        List<Difficulty> difficulties,
        List<String> cookTimeBuckets,
        RecipeStatus status,
        UUID authorId,
        String sort) {
}
