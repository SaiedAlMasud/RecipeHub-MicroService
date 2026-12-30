package com.recipehub.recipe.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.recipehub.recipe.entity.Category;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    List<Category> findAllByOrderBySortOrderAsc();

    Optional<Category> findBySlug(String slug);
}
