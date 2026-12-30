package com.recipehub.recipe.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "recipe_steps")
public class RecipeStep {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 2000)
    private String instruction;

    protected RecipeStep() {
    }

    public RecipeStep(Recipe recipe, int position, String instruction) {
        this.id = UUID.randomUUID();
        this.recipe = recipe;
        this.position = position;
        this.instruction = instruction;
    }

    public UUID getId() {
        return id;
    }

    public int getPosition() {
        return position;
    }

    public String getInstruction() {
        return instruction;
    }
}
