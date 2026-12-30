package com.recipehub.recipe.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import com.recipehub.recipe.entity.Recipe;
import com.recipehub.recipe.entity.RecipeIngredient;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

public class RecipeSearchRepositoryImpl implements RecipeSearchRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Recipe> search(RecipeSearchCriteria criteria, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Recipe> query = cb.createQuery(Recipe.class);
        Root<Recipe> root = query.from(Recipe.class);
        query.where(predicates(cb, query, root, criteria));
        query.orderBy(order(cb, root, criteria.sort()));

        TypedQuery<Recipe> typedQuery = entityManager.createQuery(query);
        typedQuery.setFirstResult((int) pageable.getOffset());
        typedQuery.setMaxResults(pageable.getPageSize());
        List<Recipe> content = typedQuery.getResultList();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Recipe> countRoot = countQuery.from(Recipe.class);
        countQuery.select(cb.count(countRoot));
        countQuery.where(predicates(cb, countQuery, countRoot, criteria));
        long total = entityManager.createQuery(countQuery).getSingleResult();

        return new PageImpl<>(content, pageable, total);
    }

    private Predicate[] predicates(
            CriteriaBuilder cb,
            CriteriaQuery<?> query,
            Root<Recipe> root,
            RecipeSearchCriteria criteria) {
        List<Predicate> predicates = new ArrayList<>();
        if (criteria.status() != null) {
            predicates.add(cb.equal(root.get("status"), criteria.status()));
        }
        predicates.add(cb.isNull(root.get("deletedAt")));
        if (criteria.authorId() != null) {
            predicates.add(cb.equal(root.get("authorId"), criteria.authorId()));
        }
        if (criteria.q() != null && !criteria.q().isBlank()) {
            String pattern = "%" + escapeLike(criteria.q().toLowerCase(Locale.ROOT)) + "%";
            Expression<String> title = cb.lower(root.get("title"));
            Predicate titleMatch = cb.like(title, pattern, '\\');

            Subquery<UUID> subquery = query.subquery(UUID.class);
            Root<RecipeIngredient> ingredient = subquery.from(RecipeIngredient.class);
            subquery.select(ingredient.get("id"));
            subquery.where(
                    cb.equal(ingredient.get("recipe"), root),
                    cb.like(cb.lower(ingredient.get("item")), pattern, '\\'));
            predicates.add(cb.or(titleMatch, cb.exists(subquery)));
        }
        if (criteria.categoryIds() != null && !criteria.categoryIds().isEmpty()) {
            predicates.add(root.get("category").get("id").in(criteria.categoryIds()));
        }
        if (criteria.difficulties() != null && !criteria.difficulties().isEmpty()) {
            predicates.add(root.get("difficulty").in(criteria.difficulties()));
        }
        if (criteria.cookTimeBuckets() != null && !criteria.cookTimeBuckets().isEmpty()) {
            Expression<Integer> total = cb.sum(root.get("prepMinutes"), root.get("cookMinutes"));
            List<Predicate> timePredicates = new ArrayList<>();
            for (String bucket : criteria.cookTimeBuckets()) {
                switch (bucket) {
                    case "under30" -> timePredicates.add(cb.lessThan(total, 30));
                    case "30to60" -> timePredicates.add(cb.between(total, 30, 60));
                    case "over60" -> timePredicates.add(cb.greaterThan(total, 60));
                    default -> {
                    }
                }
            }
            predicates.add(cb.or(timePredicates.toArray(Predicate[]::new)));
        }
        return predicates.toArray(Predicate[]::new);
    }

    private List<Order> order(CriteriaBuilder cb, Root<Recipe> root, String sort) {
        String normalized = sort == null ? "newest" : sort;
        return switch (normalized) {
            case "popular" -> List.of(
                    cb.desc(root.get("favoriteCount")),
                    cb.desc(root.get("publishedAt")),
                    cb.desc(root.get("id")));
            case "quickest" -> List.of(
                    cb.asc(cb.sum(root.get("prepMinutes"), root.get("cookMinutes"))),
                    cb.desc(root.get("publishedAt")),
                    cb.asc(root.get("id")));
            case "updated" -> List.of(
                    cb.desc(root.get("updatedAt")),
                    cb.desc(root.get("id")));
            case "created" -> List.of(
                    cb.desc(root.get("createdAt")),
                    cb.desc(root.get("id")));
            case "title" -> List.of(
                    cb.asc(cb.lower(root.get("title"))),
                    cb.asc(root.get("id")));
            default -> List.of(
                    cb.desc(root.get("publishedAt")),
                    cb.desc(root.get("createdAt")),
                    cb.asc(root.get("id")));
        };
    }

    private String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
