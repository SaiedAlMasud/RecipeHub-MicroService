package com.recipehub.interaction;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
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
class FavoriteSchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private final UUID userId = UUID.randomUUID();
    private final UUID recipeId = UUID.randomUUID();

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM favorites WHERE user_id = ?", userId);
    }

    @Test
    void primaryKeyPreventsDuplicateFavoritesAndIndexesExist() {
        jdbc.update("INSERT INTO favorites (user_id, recipe_id) VALUES (?, ?)", userId, recipeId);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM favorites WHERE user_id = ? AND recipe_id = ?",
                Integer.class, userId, recipeId)).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO favorites (user_id, recipe_id) VALUES (?, ?)", userId, recipeId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'favorites'",
                String.class))
                .contains("pk_favorites", "idx_favorites_user_created", "idx_favorites_recipe");
    }
}
