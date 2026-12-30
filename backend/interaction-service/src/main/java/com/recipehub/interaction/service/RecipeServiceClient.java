package com.recipehub.interaction.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import com.recipehub.interaction.exception.DependencyUnavailableException;
import com.recipehub.interaction.exception.RequestIdResolver;
import com.recipehub.interaction.favorite.dto.RecipeSummaryDto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class RecipeServiceClient {

    private static final Logger log = LoggerFactory.getLogger(RecipeServiceClient.class);
    private static final String INTERNAL_HEADER = "X-Internal-Api-Key";

    private final RestClient restClient;
    private final String internalApiKey;

    public RecipeServiceClient(
            @Value("${interaction.recipe-service.base-url:http://127.0.0.1:8082}") String baseUrl,
            @Value("${internal.api-key:}") String internalApiKey) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(1))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        this.internalApiKey = internalApiKey == null ? "" : internalApiKey;
    }

    public Map<UUID, RecipeSummaryDto> findPublishedSummaries(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<String> requested = new ArrayList<>();
        for (UUID id : ids) {
            if (id != null && !requested.contains(id.toString())) {
                requested.add(id.toString());
            }
        }
        try {
            RecipeSummariesResponse response = restClient.post()
                    .uri("/internal/recipes/summaries")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(INTERNAL_HEADER, internalApiKey)
                    .header(RequestIdResolver.HEADER, currentRequestId())
                    .body(new RecipeSummariesRequest(requested))
                    .retrieve()
                    .body(RecipeSummariesResponse.class);
            Map<UUID, RecipeSummaryDto> result = new LinkedHashMap<>();
            if (response != null && response.recipes() != null) {
                for (RecipeSummaryDto recipe : response.recipes()) {
                    if (recipe != null && recipe.id() != null) {
                        result.put(recipe.id(), recipe);
                    }
                }
            }
            return result;
        } catch (RuntimeException exception) {
            log.warn("Recipe summary lookup failed for {} ids ({}); marking dependency unavailable",
                    ids.size(), exception.getClass().getSimpleName());
            throw new DependencyUnavailableException();
        }
    }

    public void applyFavoriteDeltaBestEffort(UUID recipeId, int delta) {
        try {
            restClient.post()
                    .uri("/internal/recipes/{id}/favorite-count", recipeId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(INTERNAL_HEADER, internalApiKey)
                    .header(RequestIdResolver.HEADER, currentRequestId())
                    .body(new FavoriteDeltaRequest(delta))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException exception) {
            log.warn("Favorite count update failed for recipe {} ({}); ignoring due to best-effort policy",
                    recipeId, exception.getClass().getSimpleName());
        }
    }

    private String currentRequestId() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            HttpServletRequest request = servletAttributes.getRequest();
            return RequestIdResolver.resolve(request);
        }
        return UUID.randomUUID().toString();
    }

    private record RecipeSummariesRequest(List<String> recipeIds) {
    }

    private record RecipeSummariesResponse(List<RecipeSummaryDto> recipes) {
    }

    private record FavoriteDeltaRequest(int delta) {
    }
}
