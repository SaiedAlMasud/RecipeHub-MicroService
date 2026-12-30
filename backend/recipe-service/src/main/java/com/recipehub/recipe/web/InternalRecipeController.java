package com.recipehub.recipe.web;

import java.util.UUID;

import com.recipehub.recipe.dto.FavoriteCountRequest;
import com.recipehub.recipe.dto.InternalSummariesRequest;
import com.recipehub.recipe.dto.InternalSummariesResponse;
import com.recipehub.recipe.service.RecipeService;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/recipes")
public class InternalRecipeController {

    private final RecipeService recipeService;

    public InternalRecipeController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @PostMapping(
            path = "/summaries",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public InternalSummariesResponse summaries(@RequestBody InternalSummariesRequest request) {
        return recipeService.internalSummaries(request);
    }

    @PostMapping(path = "/{id}/favorite-count", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> favoriteCount(
            @PathVariable("id") UUID id,
            @RequestBody FavoriteCountRequest request) {
        recipeService.applyFavoriteCount(id, request == null ? null : request.delta());
        return ResponseEntity.noContent().build();
    }
}
