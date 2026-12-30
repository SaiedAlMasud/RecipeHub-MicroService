package com.recipehub.interaction.favorite;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteRepository extends JpaRepository<Favorite, Favorite.FavoriteId> {

    Page<Favorite> findByIdUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    @Query("""
            select f.id.recipeId from Favorite f
            where f.id.userId = :userId and f.id.recipeId in :recipeIds
            """)
    List<UUID> findRecipeIdsByUserIdAndRecipeIdIn(
            @Param("userId") UUID userId,
            @Param("recipeIds") Collection<UUID> recipeIds);

    @Modifying
    @Query("""
            delete from Favorite f
            where f.id.userId = :userId and f.id.recipeId in :recipeIds
            """)
    int deleteByUserIdAndRecipeIdIn(
            @Param("userId") UUID userId,
            @Param("recipeIds") Collection<UUID> recipeIds);

    @Modifying
    @Query("""
            delete from Favorite f
            where f.id.userId = :userId and f.id.recipeId = :recipeId
            """)
    int deleteByUserIdAndRecipeId(
            @Param("userId") UUID userId,
            @Param("recipeId") UUID recipeId);

    @Modifying
    @Query(value = """
            INSERT INTO favorites (user_id, recipe_id, created_at)
            VALUES (:userId, :recipeId, :createdAt)
            ON CONFLICT (user_id, recipe_id) DO NOTHING
            """, nativeQuery = true)
    int insertIgnore(
            @Param("userId") UUID userId,
            @Param("recipeId") UUID recipeId,
            @Param("createdAt") java.time.Instant createdAt);
}
