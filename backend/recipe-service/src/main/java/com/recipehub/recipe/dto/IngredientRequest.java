package com.recipehub.recipe.dto;

import java.math.BigDecimal;

public record IngredientRequest(BigDecimal quantity, String unit, String item) {
}
