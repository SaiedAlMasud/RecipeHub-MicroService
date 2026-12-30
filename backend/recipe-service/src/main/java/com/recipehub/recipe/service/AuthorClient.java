package com.recipehub.recipe.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.http.HttpServletRequest;

import com.recipehub.recipe.dto.AuthorSummary;
import com.recipehub.recipe.exception.RequestIdResolver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class AuthorClient {

    private static final Logger log = LoggerFactory.getLogger(AuthorClient.class);
    private static final String INTERNAL_HEADER = "X-Internal-Api-Key";

    private final RestClient restClient;
    private final String internalApiKey;
    private final Duration cacheTtl;
    private final Map<UUID, CacheEntry> cache = new ConcurrentHashMap<>();

    public AuthorClient(
            @Value("${recipe.auth-service.base-url:http://127.0.0.1:8081}") String baseUrl,
            @Value("${internal.api-key:}") String internalApiKey,
            @Value("${recipe.author-cache.ttl:60s}") Duration cacheTtl) {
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
        this.cacheTtl = cacheTtl;
    }

    public Map<UUID, AuthorSummary> findSummaries(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Instant now = Instant.now();
        Map<UUID, AuthorSummary> found = new LinkedHashMap<>();
        List<UUID> missing = new ArrayList<>();
        for (UUID id : ids) {
            if (id == null || found.containsKey(id)) {
                continue;
            }
            CacheEntry cached = cache.get(id);
            if (cached != null && cached.expiresAt().isAfter(now)) {
                found.put(id, cached.summary());
            } else if (cached != null) {
                cache.remove(id, cached);
            }
            if (!found.containsKey(id) && !missing.contains(id)) {
                missing.add(id);
            }
        }
        if (missing.isEmpty()) {
            return found;
        }
        List<String> idStrings = missing.stream().map(UUID::toString).toList();
        try {
            InternalUsersResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/internal/users")
                            .queryParam("ids", String.join(",", idStrings))
                            .build())
                    .header(INTERNAL_HEADER, internalApiKey)
                    .header(RequestIdResolver.HEADER, currentRequestId())
                    .retrieve()
                    .body(InternalUsersResponse.class);
            if (response != null && response.users() != null) {
                Instant expiresAt = Instant.now().plus(cacheTtl);
                for (InternalUser user : response.users()) {
                    if (user == null || user.id() == null || !missing.contains(user.id())) {
                        continue;
                    }
                    AuthorSummary summary = new AuthorSummary(
                            user.id(),
                            user.displayName() == null || user.displayName().isBlank()
                                    ? "Unknown cook"
                                    : user.displayName(),
                            user.avatarUrl());
                    cache.put(user.id(), new CacheEntry(summary, expiresAt));
                    found.put(user.id(), summary);
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Author summary lookup failed for {} ids ({}); using fallback",
                    missing.size(), exception.getClass().getSimpleName());
        }
        return found;
    }

    private String currentRequestId() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            HttpServletRequest request = servletAttributes.getRequest();
            return RequestIdResolver.resolve(request);
        }
        return UUID.randomUUID().toString();
    }

    private record CacheEntry(AuthorSummary summary, Instant expiresAt) {
    }

    private record InternalUsersResponse(List<InternalUser> users) {
    }

    private record InternalUser(UUID id, String displayName, String avatarUrl) {
    }
}
