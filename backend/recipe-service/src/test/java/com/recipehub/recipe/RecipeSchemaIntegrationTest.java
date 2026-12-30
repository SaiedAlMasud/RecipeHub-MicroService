package com.recipehub.recipe;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class})
@Tag("integration")
class RecipeSchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedsFixedCategoriesInDisplayOrder() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT name, slug, sort_order FROM categories ORDER BY sort_order");
        assertThat(rows).extracting(row -> row.get("name"))
                .containsExactly("Breakfast", "Lunch", "Dinner", "Dessert", "Vegetarian");
        assertThat(rows).extracting(row -> row.get("slug"))
                .containsExactly("breakfast", "lunch", "dinner", "dessert", "vegetarian");
        assertThat(rows).extracting(row -> row.get("sort_order"))
                .containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void createsTrigramExtensionAndRequiredIndexes() {
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM pg_extension WHERE extname = 'pg_trgm'", Integer.class))
                .isEqualTo(1);
        List<String> indexNames = jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'", String.class);
        assertThat(indexNames).contains(
                "idx_recipes_public_listing",
                "idx_recipes_author_updated",
                "idx_recipes_category",
                "idx_recipes_difficulty",
                "idx_recipes_popular",
                "idx_recipes_featured_rank",
                "idx_recipes_title_trgm",
                "idx_recipe_ingredients_item_trgm",
                "idx_recipe_ingredients_recipe_id",
                "idx_recipe_steps_recipe_id");
    }

    @Test
    void seedsPublishedFeaturedRecipesWithChildren() {
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM recipes WHERE status = 'PUBLISHED' AND deleted_at IS NULL AND featured = true",
                Integer.class)).isGreaterThanOrEqualTo(4);
        List<Integer> ranks = jdbc.queryForList(
                "SELECT featured_rank FROM recipes WHERE featured = true AND deleted_at IS NULL ORDER BY featured_rank",
                Integer.class);
        assertThat(ranks.subList(0, 4)).containsExactly(1, 2, 3, 4);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM recipe_ingredients WHERE recipe_id = '10000000-0000-4000-8000-000000000001'",
                Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM recipe_steps WHERE recipe_id = '10000000-0000-4000-8000-000000000001'",
                Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject(
                "SELECT total_minutes FROM (SELECT prep_minutes + cook_minutes AS total_minutes FROM recipes WHERE id = '10000000-0000-4000-8000-000000000001') t",
                Integer.class)).isEqualTo(40);
    }

    @Test
    void databaseConstraintsRejectInvalidRecipeData() {
        UUID id = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO recipes (id, author_id, title, description, category_id, difficulty,
                    prep_minutes, cook_minutes, servings, status)
                VALUES (?, ?, 'No Time', 'Invalid timings', '00000000-0000-4000-8000-000000000001',
                    'EASY', 0, 0, 2, 'DRAFT')
                """, id, author))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO recipes (id, author_id, title, description, category_id, difficulty,
                    prep_minutes, cook_minutes, servings, status)
                VALUES (?, ?, 'Missing Publish Time', 'Invalid state',
                    '00000000-0000-4000-8000-000000000001', 'EASY', 1, 1, 2, 'PUBLISHED')
                """, id, author))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO categories (id, name, slug, sort_order) VALUES (?, 'Dinner', 'dinner-2', 9)",
                UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
