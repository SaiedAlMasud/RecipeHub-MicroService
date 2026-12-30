package com.recipehub.recipe.dto;

import java.util.List;

public record HomeResponse(
        List<RecipeSummary> featured,
        List<RecipeSummary> popular,
        List<CategoryResponse> categories) {
}
