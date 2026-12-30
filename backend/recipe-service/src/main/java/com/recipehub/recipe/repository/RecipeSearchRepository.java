package com.recipehub.recipe.repository;

import com.recipehub.recipe.entity.Recipe;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface RecipeSearchRepository {

    Page<Recipe> search(RecipeSearchCriteria criteria, Pageable pageable);
}
