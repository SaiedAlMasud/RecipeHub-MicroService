package com.recipehub.recipe.dto;

import java.util.List;

public record InternalSummariesRequest(List<String> recipeIds) {
}
