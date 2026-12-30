package com.recipehub.interaction.favorite.dto;

import java.util.List;
import java.util.UUID;

public record FavoriteStatusResponse(List<UUID> favoritedRecipeIds) {
}
