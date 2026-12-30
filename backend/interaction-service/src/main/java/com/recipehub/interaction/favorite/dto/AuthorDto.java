package com.recipehub.interaction.favorite.dto;

import java.util.UUID;

public record AuthorDto(UUID id, String displayName, String avatarUrl) {
}
