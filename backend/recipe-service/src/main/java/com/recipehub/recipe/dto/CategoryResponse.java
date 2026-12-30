package com.recipehub.recipe.dto;

import java.util.UUID;

public record CategoryResponse(UUID id, String name, String slug, int sortOrder) {
}
