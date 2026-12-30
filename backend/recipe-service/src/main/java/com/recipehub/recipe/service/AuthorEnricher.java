package com.recipehub.recipe.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.recipehub.recipe.dto.AuthorSummary;

import org.springframework.stereotype.Service;

@Service
public class AuthorEnricher {

    private static final String FALLBACK_NAME = "Unknown cook";

    private final AuthorClient authorClient;

    public AuthorEnricher(AuthorClient authorClient) {
        this.authorClient = authorClient;
    }

    public Map<UUID, AuthorSummary> enrich(Collection<UUID> authorIds) {
        Map<UUID, AuthorSummary> resolved = authorClient.findSummaries(authorIds);
        Map<UUID, AuthorSummary> result = new LinkedHashMap<>();
        if (authorIds == null) {
            return result;
        }
        for (UUID id : authorIds) {
            if (id == null || result.containsKey(id)) {
                continue;
            }
            AuthorSummary summary = resolved.get(id);
            result.put(id, summary != null ? summary : fallback(id));
        }
        return result;
    }

    public AuthorSummary one(UUID authorId) {
        return enrich(java.util.List.of(authorId)).get(authorId);
    }

    private AuthorSummary fallback(UUID id) {
        return new AuthorSummary(id, FALLBACK_NAME, null);
    }
}
