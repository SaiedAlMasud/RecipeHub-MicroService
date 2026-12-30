package com.recipehub.recipe.dto;

import java.math.BigDecimal;

public record IngredientResponse(
        int position,
        BigDecimal quantity,
        String unit,
        String item) {
}
