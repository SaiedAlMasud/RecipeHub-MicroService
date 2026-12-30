package com.recipehub.recipe.entity;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "recipe_ingredients")
public class RecipeIngredient {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @Column(nullable = false)
    private int position;

    @Column(precision = 10, scale = 2)
    private BigDecimal quantity;

    @Column(length = 50)
    private String unit;

    @Column(nullable = false, length = 200)
    private String item;

    protected RecipeIngredient() {
    }

    public RecipeIngredient(
            Recipe recipe,
            int position,
            BigDecimal quantity,
            String unit,
            String item) {
        this.id = UUID.randomUUID();
        this.recipe = recipe;
        this.position = position;
        this.quantity = quantity;
        this.unit = unit;
        this.item = item;
    }

    public UUID getId() {
        return id;
    }

    public int getPosition() {
        return position;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public String getUnit() {
        return unit;
    }

    public String getItem() {
        return item;
    }
}
