package com.recipehub.recipe.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "recipes")
public class Recipe {

    @Id
    private UUID id;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 1000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Difficulty difficulty;

    @Column(name = "prep_minutes", nullable = false)
    private int prepMinutes;

    @Column(name = "cook_minutes", nullable = false)
    private int cookMinutes;

    @Column(nullable = false)
    private int servings;

    @Column(name = "cook_tip", length = 500)
    private String cookTip;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private RecipeStatus status;

    @Column(nullable = false)
    private boolean featured;

    @Column(name = "featured_rank")
    private Integer featuredRank;

    @Column(name = "favorite_count", nullable = false)
    private int favoriteCount;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @OneToMany(mappedBy = "recipe", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<RecipeIngredient> ingredients = new ArrayList<>();

    @OneToMany(mappedBy = "recipe", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<RecipeStep> steps = new ArrayList<>();

    protected Recipe() {
    }

    public Recipe(
            UUID authorId,
            String title,
            String description,
            Category category,
            Difficulty difficulty,
            int prepMinutes,
            int cookMinutes,
            int servings,
            String cookTip,
            String imageUrl,
            RecipeStatus status,
            Instant now) {
        this.id = UUID.randomUUID();
        this.authorId = authorId;
        this.title = title;
        this.description = description;
        this.category = category;
        this.difficulty = difficulty;
        this.prepMinutes = prepMinutes;
        this.cookMinutes = cookMinutes;
        this.servings = servings;
        this.cookTip = cookTip;
        this.imageUrl = imageUrl;
        this.status = status;
        this.featured = false;
        this.featuredRank = null;
        this.favoriteCount = 0;
        this.publishedAt = status == RecipeStatus.PUBLISHED ? now : null;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateContent(
            String title,
            String description,
            Category category,
            Difficulty difficulty,
            int prepMinutes,
            int cookMinutes,
            int servings,
            String cookTip,
            String imageUrl,
            RecipeStatus status,
            Instant now) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.difficulty = difficulty;
        this.prepMinutes = prepMinutes;
        this.cookMinutes = cookMinutes;
        this.servings = servings;
        this.cookTip = cookTip;
        this.imageUrl = imageUrl;
        this.status = status;
        if (status == RecipeStatus.PUBLISHED && this.publishedAt == null) {
            this.publishedAt = now;
        }
        this.updatedAt = now;
    }

    public void clearChildren() {
        ingredients.clear();
        steps.clear();
    }

    public void replaceIngredients(List<IngredientInput> inputs) {
        ingredients.clear();
        int position = 1;
        for (IngredientInput input : inputs) {
            ingredients.add(new RecipeIngredient(
                    this, position++, input.quantity(), input.unit(), input.item()));
        }
    }

    public void replaceSteps(List<String> instructions) {
        steps.clear();
        int position = 1;
        for (String instruction : instructions) {
            steps.add(new RecipeStep(this, position++, instruction));
        }
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
        this.updatedAt = now;
    }

    public record IngredientInput(BigDecimal quantity, String unit, String item) {
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public int getPrepMinutes() {
        return prepMinutes;
    }

    public int getCookMinutes() {
        return cookMinutes;
    }

    public int getTotalMinutes() {
        return prepMinutes + cookMinutes;
    }

    public int getServings() {
        return servings;
    }

    public String getCookTip() {
        return cookTip;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public RecipeStatus getStatus() {
        return status;
    }

    public boolean isFeatured() {
        return featured;
    }

    public Integer getFeaturedRank() {
        return featuredRank;
    }

    public int getFavoriteCount() {
        return favoriteCount;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public List<RecipeIngredient> getIngredients() {
        return Collections.unmodifiableList(ingredients);
    }

    public List<RecipeStep> getSteps() {
        return Collections.unmodifiableList(steps);
    }
}
