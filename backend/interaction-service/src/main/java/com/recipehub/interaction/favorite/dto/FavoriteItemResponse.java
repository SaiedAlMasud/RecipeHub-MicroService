package com.recipehub.interaction.favorite.dto;

import java.time.Instant;
import java.util.UUID;

public record FavoriteItemResponse(
        UUID recipeId,
        Instant favoritedAt,
        RecipeSummaryDto recipe) {
}
