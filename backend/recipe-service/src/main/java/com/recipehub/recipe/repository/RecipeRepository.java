package com.recipehub.recipe.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.recipehub.recipe.entity.Recipe;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecipeRepository
        extends JpaRepository<Recipe, UUID>, JpaSpecificationExecutor<Recipe>, RecipeSearchRepository {

    Optional<Recipe> findByIdAndDeletedAtIsNull(UUID id);

    Optional<Recipe> findByIdAndAuthorIdAndDeletedAtIsNull(UUID id, UUID authorId);

    Page<Recipe> findByAuthorIdAndDeletedAtIsNull(UUID authorId, Pageable pageable);

    Page<Recipe> findByAuthorIdAndStatusAndDeletedAtIsNull(
            UUID authorId, com.recipehub.recipe.entity.RecipeStatus status, Pageable pageable);

    List<Recipe> findByFeaturedTrueAndStatusAndDeletedAtIsNullOrderByFeaturedRankAsc(
            com.recipehub.recipe.entity.RecipeStatus status, Pageable pageable);

    List<Recipe> findByStatusAndDeletedAtIsNullOrderByFavoriteCountDescPublishedAtDesc(
            com.recipehub.recipe.entity.RecipeStatus status, Pageable pageable);

    @Query("""
            select r from Recipe r
            where r.id in :ids
              and r.status = com.recipehub.recipe.entity.RecipeStatus.PUBLISHED
              and r.deletedAt is null
            """)
    List<Recipe> findPublicByIdIn(@Param("ids") List<UUID> ids);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Recipe r
            set r.favoriteCount = case
                when r.favoriteCount + :delta < 0 then 0
                else r.favoriteCount + :delta
            end
            where r.id = :id
              and r.deletedAt is null
            """)
    int applyFavoriteDelta(@Param("id") UUID id, @Param("delta") int delta);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Recipe r
            set r.deletedAt = :now, r.updatedAt = :now
            where r.id = :id
              and r.authorId = :authorId
              and r.deletedAt is null
            """)
    int softDeleteOwned(
            @Param("id") UUID id,
            @Param("authorId") UUID authorId,
            @Param("now") Instant now);
}
