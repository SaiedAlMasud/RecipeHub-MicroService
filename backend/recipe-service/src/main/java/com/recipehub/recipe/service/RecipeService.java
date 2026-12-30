package com.recipehub.recipe.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.recipehub.recipe.dto.AuthorSummary;
import com.recipehub.recipe.dto.CategoryRef;
import com.recipehub.recipe.dto.CategoryResponse;
import com.recipehub.recipe.dto.HomeResponse;
import com.recipehub.recipe.dto.IngredientResponse;
import com.recipehub.recipe.dto.InternalSummariesRequest;
import com.recipehub.recipe.dto.InternalSummariesResponse;
import com.recipehub.recipe.dto.PageResponse;
import com.recipehub.recipe.dto.RecipeDetail;
import com.recipehub.recipe.dto.RecipeSummary;
import com.recipehub.recipe.dto.RecipeUpsertRequest;
import com.recipehub.recipe.dto.StepResponse;
import com.recipehub.recipe.entity.Category;
import com.recipehub.recipe.entity.Difficulty;
import com.recipehub.recipe.entity.Recipe;
import com.recipehub.recipe.entity.RecipeIngredient;
import com.recipehub.recipe.entity.RecipeStatus;
import com.recipehub.recipe.entity.RecipeStep;
import com.recipehub.recipe.exception.ApiErrorDetail;
import com.recipehub.recipe.exception.ForbiddenException;
import com.recipehub.recipe.exception.ResourceNotFoundException;
import com.recipehub.recipe.exception.ValidationFailedException;
import com.recipehub.recipe.repository.CategoryRepository;
import com.recipehub.recipe.repository.RecipeRepository;
import com.recipehub.recipe.repository.RecipeSearchCriteria;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecipeService {

    private static final int HOME_LIMIT = 6;
    private static final Set<String> COOK_TIME_VALUES = Set.of("under30", "30to60", "over60");
    private static final Set<String> BROWSE_SORTS = Set.of("newest", "popular", "quickest");
    private static final Set<String> MINE_SORTS = Set.of("updated", "created", "title");

    private final RecipeRepository recipeRepository;
    private final CategoryRepository categoryRepository;
    private final RecipeValidator validator;
    private final AuthorEnricher authorEnricher;

    public RecipeService(
            RecipeRepository recipeRepository,
            CategoryRepository categoryRepository,
            RecipeValidator validator,
            AuthorEnricher authorEnricher) {
        this.recipeRepository = recipeRepository;
        this.categoryRepository = categoryRepository;
        this.validator = validator;
        this.authorEnricher = authorEnricher;
    }

    @Transactional(readOnly = true)
    public HomeResponse home() {
        List<CategoryResponse> categories = categoryRepository.findAllByOrderBySortOrderAsc().stream()
                .map(this::toCategoryResponse)
                .toList();
        List<Recipe> featured = recipeRepository
                .findByFeaturedTrueAndStatusAndDeletedAtIsNullOrderByFeaturedRankAsc(
                        RecipeStatus.PUBLISHED, PageRequest.of(0, HOME_LIMIT));
        List<Recipe> popular = recipeRepository
                .findByStatusAndDeletedAtIsNullOrderByFavoriteCountDescPublishedAtDesc(
                        RecipeStatus.PUBLISHED, PageRequest.of(0, HOME_LIMIT));
        Set<UUID> authorIds = new LinkedHashSet<>();
        featured.forEach(recipe -> authorIds.add(recipe.getAuthorId()));
        popular.forEach(recipe -> authorIds.add(recipe.getAuthorId()));
        Map<UUID, AuthorSummary> authors = authorEnricher.enrich(authorIds);
        return new HomeResponse(
                featured.stream().map(recipe -> toSummary(recipe, authors)).toList(),
                popular.stream().map(recipe -> toSummary(recipe, authors)).toList(),
                categories);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> categories() {
        return categoryRepository.findAllByOrderBySortOrderAsc().stream()
                .map(this::toCategoryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<RecipeSummary> browse(
            String q,
            List<String> categoryParams,
            List<String> difficultyParams,
            List<String> cookTimeParams,
            String sort,
            String pageRaw,
            String sizeRaw) {
        PageRequest pageable = parsePage(pageRaw, sizeRaw);
        List<ApiErrorDetail> details = new ArrayList<>();

        String query = q == null ? null : q.trim();
        if (query != null && query.isEmpty()) {
            query = null;
        }
        if (query != null && query.length() > 100) {
            details.add(new ApiErrorDetail("q", "must be at most 100 characters"));
        }

        List<Category> allCategories = categoryRepository.findAllByOrderBySortOrderAsc();
        Map<String, UUID> categoryIdBySlug = new LinkedHashMap<>();
        for (Category category : allCategories) {
            categoryIdBySlug.put(category.getSlug(), category.getId());
        }
        List<UUID> categoryIds = new ArrayList<>();
        for (String value : expand(categoryParams)) {
            UUID id = categoryIdBySlug.get(value);
            if (id == null) {
                details.add(new ApiErrorDetail("category", "contains an unknown category slug"));
            } else if (!categoryIds.contains(id)) {
                categoryIds.add(id);
            }
        }

        List<Difficulty> difficulties = new ArrayList<>();
        for (String value : expand(difficultyParams)) {
            try {
                Difficulty difficulty = Difficulty.valueOf(value.toUpperCase(Locale.ROOT));
                if (!difficulties.contains(difficulty)) {
                    difficulties.add(difficulty);
                }
            } catch (IllegalArgumentException exception) {
                details.add(new ApiErrorDetail("difficulty", "must contain EASY, MEDIUM, or HARD"));
            }
        }

        List<String> cookTimes = new ArrayList<>();
        for (String value : expand(cookTimeParams)) {
            if (!COOK_TIME_VALUES.contains(value)) {
                details.add(new ApiErrorDetail(
                        "cookTime", "must contain under30, 30to60, or over60"));
            } else if (!cookTimes.contains(value)) {
                cookTimes.add(value);
            }
        }

        String normalizedSort = sort == null || sort.isBlank() ? "newest" : sort.trim();
        if (!BROWSE_SORTS.contains(normalizedSort)) {
            details.add(new ApiErrorDetail("sort", "must be newest, popular, or quickest"));
        }
        if (!details.isEmpty()) {
            throw new ValidationFailedException(details);
        }

        Page<Recipe> page = recipeRepository.search(
                new RecipeSearchCriteria(
                        query, categoryIds, difficulties, cookTimes, RecipeStatus.PUBLISHED, null, normalizedSort),
                pageable);
        return toPage(page, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<RecipeSummary> mine(
            UUID userId,
            String statusRaw,
            String sortRaw,
            String pageRaw,
            String sizeRaw) {
        PageRequest pageable = parsePage(pageRaw, sizeRaw);
        List<ApiErrorDetail> details = new ArrayList<>();

        RecipeStatus status = null;
        if (statusRaw != null && !statusRaw.isBlank()) {
            try {
                status = RecipeStatus.valueOf(statusRaw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                details.add(new ApiErrorDetail("status", "must be DRAFT or PUBLISHED"));
            }
        }
        String sort = sortRaw == null || sortRaw.isBlank() ? "updated" : sortRaw.trim();
        if (!MINE_SORTS.contains(sort)) {
            details.add(new ApiErrorDetail("sort", "must be updated, created, or title"));
        }
        if (!details.isEmpty()) {
            throw new ValidationFailedException(details);
        }

        Page<Recipe> page = recipeRepository.search(
                new RecipeSearchCriteria(null, List.of(), List.of(), List.of(), status, userId, sort),
                pageable);
        return toPage(page, pageable);
    }

    @Transactional(readOnly = true)
    public RecipeDetail detail(UUID recipeId, UUID callerId) {
        Recipe recipe = recipeRepository.findByIdAndDeletedAtIsNull(recipeId)
                .orElseThrow(ResourceNotFoundException::new);
        if (recipe.getStatus() == RecipeStatus.DRAFT
                && (callerId == null || !callerId.equals(recipe.getAuthorId()))) {
            throw new ResourceNotFoundException();
        }
        return toDetail(recipe, authorEnricher.one(recipe.getAuthorId()));
    }

    @Transactional
    public RecipeDetail create(UUID authorId, RecipeUpsertRequest request) {
        RecipeValidator.ValidatedRecipe validated = validator.validate(request, false);
        Instant now = now();
        Recipe recipe = new Recipe(
                authorId,
                validated.title(),
                validated.description(),
                validated.category(),
                validated.difficulty(),
                validated.prepMinutes(),
                validated.cookMinutes(),
                validated.servings(),
                validated.cookTip(),
                validated.imageUrl(),
                validated.status(),
                now);
        recipe.replaceIngredients(validated.ingredients());
        recipe.replaceSteps(validated.steps());
        recipeRepository.save(recipe);
        return toDetail(recipe, authorEnricher.one(recipe.getAuthorId()));
    }

    @Transactional
    public RecipeDetail update(UUID recipeId, UUID callerId, RecipeUpsertRequest request) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(ResourceNotFoundException::new);
        if (recipe.getDeletedAt() != null) {
            throw new ResourceNotFoundException();
        }
        authorizeOwner(recipe, callerId);
        RecipeValidator.ValidatedRecipe validated = validator.validate(request, true);
        recipe.updateContent(
                validated.title(),
                validated.description(),
                validated.category(),
                validated.difficulty(),
                validated.prepMinutes(),
                validated.cookMinutes(),
                validated.servings(),
                validated.cookTip(),
                validated.imageUrl(),
                validated.status(),
                now());
        recipe.clearChildren();
        recipeRepository.flush();
        recipe.replaceIngredients(validated.ingredients());
        recipe.replaceSteps(validated.steps());
        recipeRepository.save(recipe);
        return toDetail(recipe, authorEnricher.one(recipe.getAuthorId()));
    }

    @Transactional
    public void delete(UUID recipeId, UUID callerId) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!callerId.equals(recipe.getAuthorId())) {
            if (recipe.getDeletedAt() == null && recipe.getStatus() == RecipeStatus.PUBLISHED) {
                throw new ForbiddenException();
            }
            throw new ResourceNotFoundException();
        }
        if (recipe.getDeletedAt() == null) {
            recipe.softDelete(now());
            recipeRepository.save(recipe);
        }
    }

    @Transactional(readOnly = true)
    public InternalSummariesResponse internalSummaries(InternalSummariesRequest request) {
        List<ApiErrorDetail> details = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        if (request == null || request.recipeIds() == null
                || request.recipeIds().isEmpty() || request.recipeIds().size() > 100) {
            details.add(new ApiErrorDetail("recipeIds", "must contain 1 to 100 UUIDs"));
        } else {
            for (String raw : request.recipeIds()) {
                if (raw == null || raw.isBlank()) {
                    details.add(new ApiErrorDetail("recipeIds", "contains an invalid UUID"));
                    continue;
                }
                try {
                    UUID id = UUID.fromString(raw.trim());
                    if (!ids.contains(id)) {
                        ids.add(id);
                    }
                } catch (IllegalArgumentException exception) {
                    details.add(new ApiErrorDetail("recipeIds", "contains an invalid UUID"));
                }
            }
        }
        if (!details.isEmpty()) {
            throw new ValidationFailedException(details);
        }
        List<Recipe> found = recipeRepository.findPublicByIdIn(ids);
        Map<UUID, Recipe> byId = new LinkedHashMap<>();
        found.forEach(recipe -> byId.put(recipe.getId(), recipe));
        List<Recipe> ordered = ids.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
        Set<UUID> authorIds = new LinkedHashSet<>();
        ordered.forEach(recipe -> authorIds.add(recipe.getAuthorId()));
        Map<UUID, AuthorSummary> authors = authorEnricher.enrich(authorIds);
        return new InternalSummariesResponse(
                ordered.stream().map(recipe -> toSummary(recipe, authors)).toList());
    }

    @Transactional
    public void applyFavoriteCount(UUID recipeId, Integer delta) {
        if (delta == null || (delta != 1 && delta != -1)) {
            throw new ValidationFailedException("delta", "must be 1 or -1");
        }
        int updated = recipeRepository.applyFavoriteDelta(recipeId, delta);
        if (updated == 0) {
            throw new ResourceNotFoundException();
        }
    }

    private Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private void authorizeOwner(Recipe recipe, UUID callerId) {
        if (!recipe.getAuthorId().equals(callerId)) {
            if (recipe.getStatus() == RecipeStatus.PUBLISHED) {
                throw new ForbiddenException();
            }
            throw new ResourceNotFoundException();
        }
    }

    private PageResponse<RecipeSummary> toPage(Page<Recipe> page, PageRequest pageable) {
        Set<UUID> authorIds = new LinkedHashSet<>();
        page.getContent().forEach(recipe -> authorIds.add(recipe.getAuthorId()));
        Map<UUID, AuthorSummary> authors = authorEnricher.enrich(authorIds);
        List<RecipeSummary> content = page.getContent().stream()
                .map(recipe -> toSummary(recipe, authors))
                .toList();
        return new PageResponse<>(
                content,
                pageable.getPageNumber() + 1,
                pageable.getPageSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private PageRequest parsePage(String pageRaw, String sizeRaw) {
        List<ApiErrorDetail> details = new ArrayList<>();
        int page = parseInt(pageRaw, 1, "page", 1, Integer.MAX_VALUE, details);
        int size = parseInt(sizeRaw, 9, "size", 1, 50, details);
        if (!details.isEmpty()) {
            throw new ValidationFailedException(details);
        }
        return PageRequest.of(page - 1, size);
    }

    private int parseInt(
            String raw,
            int defaultValue,
            String field,
            int min,
            int max,
            List<ApiErrorDetail> details) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < min || (max != Integer.MAX_VALUE && value > max)) {
                details.add(new ApiErrorDetail(field, max == Integer.MAX_VALUE
                        ? "must be at least " + min
                        : "must be between " + min + " and " + max));
            }
            return value;
        } catch (NumberFormatException exception) {
            details.add(new ApiErrorDetail(field, "must be an integer"));
            return defaultValue;
        }
    }

    private List<String> expand(List<String> params) {
        if (params == null) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String param : params) {
            if (param == null) {
                continue;
            }
            Arrays.stream(param.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .forEach(values::add);
        }
        return values;
    }

    private CategoryResponse toCategoryResponse(Category category) {
        return new CategoryResponse(
                category.getId(), category.getName(), category.getSlug(), category.getSortOrder());
    }

    private CategoryRef toCategoryRef(Category category) {
        return new CategoryRef(category.getId(), category.getName(), category.getSlug());
    }

    private RecipeSummary toSummary(Recipe recipe, Map<UUID, AuthorSummary> authors) {
        AuthorSummary author = authors.get(recipe.getAuthorId());
        if (author == null) {
            author = new AuthorSummary(recipe.getAuthorId(), "Unknown cook", null);
        }
        return new RecipeSummary(
                recipe.getId(),
                recipe.getTitle(),
                recipe.getDescription(),
                toCategoryRef(recipe.getCategory()),
                recipe.getDifficulty(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getTotalMinutes(),
                recipe.getServings(),
                recipe.getImageUrl(),
                recipe.getStatus(),
                author,
                recipe.getFavoriteCount(),
                recipe.getPublishedAt(),
                recipe.getUpdatedAt());
    }

    private RecipeDetail toDetail(Recipe recipe, AuthorSummary author) {
        List<IngredientResponse> ingredients = new ArrayList<>();
        for (RecipeIngredient ingredient : recipe.getIngredients()) {
            BigDecimal quantity = ingredient.getQuantity();
            ingredients.add(new IngredientResponse(
                    ingredient.getPosition(),
                    quantity,
                    ingredient.getUnit(),
                    ingredient.getItem()));
        }
        List<StepResponse> steps = new ArrayList<>();
        for (RecipeStep step : recipe.getSteps()) {
            steps.add(new StepResponse(step.getPosition(), step.getInstruction()));
        }
        return new RecipeDetail(
                recipe.getId(),
                recipe.getTitle(),
                recipe.getDescription(),
                toCategoryRef(recipe.getCategory()),
                recipe.getDifficulty(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getTotalMinutes(),
                recipe.getServings(),
                recipe.getImageUrl(),
                recipe.getStatus(),
                author,
                recipe.getFavoriteCount(),
                recipe.getPublishedAt(),
                recipe.getUpdatedAt(),
                recipe.getCookTip(),
                ingredients,
                steps,
                recipe.getCreatedAt());
    }
}
