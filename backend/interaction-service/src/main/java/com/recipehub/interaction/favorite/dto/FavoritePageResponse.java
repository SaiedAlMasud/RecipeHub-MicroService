package com.recipehub.interaction.favorite.dto;

import java.util.List;

public record FavoritePageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
