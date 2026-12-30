package com.recipehub.recipe.dto;

import java.util.UUID;

public record CategoryRef(UUID id, String name, String slug) {
}
