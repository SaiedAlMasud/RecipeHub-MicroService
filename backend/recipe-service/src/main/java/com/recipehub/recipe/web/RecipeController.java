package com.recipehub.recipe.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.recipehub.recipe.dto.PageResponse;
import com.recipehub.recipe.dto.RecipeDetail;
import com.recipehub.recipe.dto.RecipeSummary;
import com.recipehub.recipe.dto.RecipeUpsertRequest;
import com.recipehub.recipe.service.RecipeService;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recipes")
public class RecipeController {

    private final RecipeService recipeService;

    public RecipeController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public PageResponse<RecipeSummary> browse(
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) List<String> category,
            @RequestParam(name = "difficulty", required = false) List<String> difficulty,
            @RequestParam(name = "cookTime", required = false) List<String> cookTime,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return recipeService.browse(q, category, difficulty, cookTime, sort, page, size);
    }

    @GetMapping(path = "/mine", produces = MediaType.APPLICATION_JSON_VALUE)
    public PageResponse<RecipeSummary> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return recipeService.mine(userId(jwt), status, sort, page, size);
    }

    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public RecipeDetail detail(
            @PathVariable("id") UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return recipeService.detail(id, jwt == null ? null : userId(jwt));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RecipeDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody RecipeUpsertRequest request) {
        RecipeDetail created = recipeService.create(userId(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/recipes/" + created.id())).body(created);
    }

    @PutMapping(
            path = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public RecipeDetail update(
            @PathVariable("id") UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody RecipeUpsertRequest request) {
        return recipeService.update(id, userId(jwt), request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable("id") UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        recipeService.delete(id, userId(jwt));
        return ResponseEntity.noContent().build();
    }

    private UUID userId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AuthenticationException("Missing subject") {
            };
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException exception) {
            throw new AuthenticationException("Invalid subject") {
            };
        }
    }
}
