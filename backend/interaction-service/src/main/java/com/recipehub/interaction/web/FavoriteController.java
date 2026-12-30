package com.recipehub.interaction.web;

import java.util.UUID;

import com.recipehub.interaction.favorite.dto.FavoriteItemResponse;
import com.recipehub.interaction.favorite.dto.FavoritePageResponse;
import com.recipehub.interaction.favorite.dto.FavoriteStatusResponse;
import com.recipehub.interaction.service.FavoriteService;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public FavoritePageResponse<FavoriteItemResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return favoriteService.list(userId(jwt), page, size);
    }

    @PutMapping("/{recipeId}")
    public ResponseEntity<Void> add(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("recipeId") UUID recipeId) {
        favoriteService.add(userId(jwt), recipeId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{recipeId}")
    public ResponseEntity<Void> remove(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("recipeId") UUID recipeId) {
        favoriteService.remove(userId(jwt), recipeId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public FavoriteStatusResponse status(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "recipeIds", required = false) String recipeIds) {
        return favoriteService.status(userId(jwt), recipeIds);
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
