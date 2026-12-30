package com.recipehub.interaction.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.recipehub.interaction.exception.ApiErrorDetail;
import com.recipehub.interaction.exception.RecipeNotFoundException;
import com.recipehub.interaction.exception.ValidationFailedException;
import com.recipehub.interaction.favorite.Favorite;
import com.recipehub.interaction.favorite.FavoriteRepository;
import com.recipehub.interaction.favorite.dto.FavoriteItemResponse;
import com.recipehub.interaction.favorite.dto.FavoritePageResponse;
import com.recipehub.interaction.favorite.dto.FavoriteStatusResponse;
import com.recipehub.interaction.favorite.dto.RecipeSummaryDto;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final RecipeServiceClient recipeServiceClient;

    public FavoriteService(
            FavoriteRepository favoriteRepository,
            RecipeServiceClient recipeServiceClient) {
        this.favoriteRepository = favoriteRepository;
        this.recipeServiceClient = recipeServiceClient;
    }

    @Transactional
    public FavoritePageResponse<FavoriteItemResponse> list(
            UUID userId, String pageRaw, String sizeRaw) {
        PageRequest pageable = parsePage(pageRaw, sizeRaw);
        Page<Favorite> page = favoriteRepository
                .findByIdUserIdOrderByCreatedAtDesc(userId, pageable);
        if (page.getContent().isEmpty()) {
            return new FavoritePageResponse<>(List.of(), pageable.getPageNumber() + 1,
                    pageable.getPageSize(), page.getTotalElements(), page.getTotalPages());
        }
        Set<UUID> recipeIds = new LinkedHashSet<>();
        for (Favorite favorite : page.getContent()) {
            recipeIds.add(favorite.getId().getRecipeId());
        }
        Map<UUID, RecipeSummaryDto> summaries =
                recipeServiceClient.findPublishedSummaries(recipeIds);
        List<UUID> missing = recipeIds.stream()
                .filter(id -> !summaries.containsKey(id))
                .toList();
        if (!missing.isEmpty()) {
            favoriteRepository.deleteByUserIdAndRecipeIdIn(userId, missing);
        }
        List<FavoriteItemResponse> content = new ArrayList<>();
        for (Favorite favorite : page.getContent()) {
            UUID recipeId = favorite.getId().getRecipeId();
            RecipeSummaryDto recipe = summaries.get(recipeId);
            if (recipe != null) {
                content.add(new FavoriteItemResponse(recipeId, favorite.getCreatedAt(), recipe));
            }
        }
        long totalElements = Math.max(0, page.getTotalElements() - missing.size());
        int totalPages = totalElements == 0
                ? 0
                : (int) ((totalElements + pageable.getPageSize() - 1) / pageable.getPageSize());
        return new FavoritePageResponse<>(
                content,
                pageable.getPageNumber() + 1,
                pageable.getPageSize(),
                totalElements,
                totalPages);
    }

    @Transactional
    public void add(UUID userId, UUID recipeId) {
        Map<UUID, RecipeSummaryDto> summaries =
                recipeServiceClient.findPublishedSummaries(List.of(recipeId));
        if (!summaries.containsKey(recipeId)) {
            throw new RecipeNotFoundException();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        int inserted = favoriteRepository.insertIgnore(userId, recipeId, now);
        if (inserted == 1) {
            recipeServiceClient.applyFavoriteDeltaBestEffort(recipeId, 1);
        }
    }

    @Transactional
    public void remove(UUID userId, UUID recipeId) {
        int deleted = favoriteRepository.deleteByUserIdAndRecipeId(userId, recipeId);
        if (deleted > 0) {
            recipeServiceClient.applyFavoriteDeltaBestEffort(recipeId, -1);
        }
    }

    @Transactional(readOnly = true)
    public FavoriteStatusResponse status(UUID userId, String rawRecipeIds) {
        if (rawRecipeIds == null || rawRecipeIds.isBlank()) {
            throw new ValidationFailedException(
                    "recipeIds", "must contain 1 to 100 comma-separated UUIDs");
        }
        String[] parts = rawRecipeIds.split(",", -1);
        if (parts.length < 1 || parts.length > 100) {
            throw new ValidationFailedException(
                    "recipeIds", "must contain 1 to 100 comma-separated UUIDs");
        }
        Set<UUID> requested = new LinkedHashSet<>();
        for (String part : parts) {
            String candidate = part.trim();
            if (candidate.isEmpty()) {
                throw new ValidationFailedException("recipeIds", "contains an invalid UUID");
            }
            try {
                requested.add(UUID.fromString(candidate));
            } catch (IllegalArgumentException exception) {
                throw new ValidationFailedException("recipeIds", "contains an invalid UUID");
            }
        }
        Set<UUID> found = new HashSet<>(
                favoriteRepository.findRecipeIdsByUserIdAndRecipeIdIn(userId, requested));
        List<UUID> ordered = requested.stream().filter(found::contains).toList();
        return new FavoriteStatusResponse(ordered);
    }

    private PageRequest parsePage(String pageRaw, String sizeRaw) {
        List<ApiErrorDetail> details = new ArrayList<>();
        int page = parseInt(pageRaw, 1, "page", 1, Integer.MAX_VALUE, details);
        int size = parseInt(sizeRaw, 9, "size", 1, 50, details);
        if (!details.isEmpty()) {
            throw new ValidationFailedException(details);
        }
        return PageRequest.of(page - 1, size);
    }

    private int parseInt(
            String raw,
            int defaultValue,
            String field,
            int min,
            int max,
            List<ApiErrorDetail> details) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < min || (max != Integer.MAX_VALUE && value > max)) {
                details.add(new ApiErrorDetail(field, max == Integer.MAX_VALUE
                        ? "must be at least " + min
                        : "must be between " + min + " and " + max));
            }
            return value;
        } catch (NumberFormatException exception) {
            details.add(new ApiErrorDetail(field, "must be an integer"));
            return defaultValue;
        }
    }
}
