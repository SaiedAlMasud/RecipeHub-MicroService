package com.recipehub.interaction.favorite;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "favorites")
public class Favorite {

    @EmbeddedId
    private FavoriteId id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Favorite() {
    }

    public Favorite(UUID userId, UUID recipeId, Instant createdAt) {
        this.id = new FavoriteId(userId, recipeId);
        this.createdAt = createdAt;
    }

    public FavoriteId getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Embeddable
    public static class FavoriteId implements Serializable {

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        @Column(name = "recipe_id", nullable = false)
        private UUID recipeId;

        protected FavoriteId() {
        }

        public FavoriteId(UUID userId, UUID recipeId) {
            this.userId = Objects.requireNonNull(userId);
            this.recipeId = Objects.requireNonNull(recipeId);
        }

        public UUID getUserId() {
            return userId;
        }

        public UUID getRecipeId() {
            return recipeId;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof FavoriteId that)) {
                return false;
            }
            return Objects.equals(userId, that.userId) && Objects.equals(recipeId, that.recipeId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, recipeId);
        }
    }
}
