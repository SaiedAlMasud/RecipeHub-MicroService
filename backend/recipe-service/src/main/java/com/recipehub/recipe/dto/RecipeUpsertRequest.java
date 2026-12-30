package com.recipehub.recipe.dto;

import java.util.List;
import java.util.UUID;

public record RecipeUpsertRequest(
        String title,
        String description,
        UUID categoryId,
        String difficulty,
        Integer prepMinutes,
        Integer cookMinutes,
        Integer servings,
        String cookTip,
        String imageUrl,
        String status,
        List<IngredientRequest> ingredients,
        List<String> steps) {
}
