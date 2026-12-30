package com.recipehub.recipe.service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.recipehub.recipe.dto.IngredientRequest;
import com.recipehub.recipe.dto.RecipeUpsertRequest;
import com.recipehub.recipe.entity.Category;
import com.recipehub.recipe.entity.Difficulty;
import com.recipehub.recipe.entity.Recipe;
import com.recipehub.recipe.entity.RecipeStatus;
import com.recipehub.recipe.exception.ApiErrorDetail;
import com.recipehub.recipe.exception.ValidationFailedException;
import com.recipehub.recipe.repository.CategoryRepository;

import org.springframework.stereotype.Component;

@Component
public class RecipeValidator {

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("999999.99");
    private static final int MAX_IMAGE_URL_LENGTH = 2048;

    private final CategoryRepository categoryRepository;

    public RecipeValidator(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public ValidatedRecipe validate(RecipeUpsertRequest request, boolean requireStatus) {
        List<ApiErrorDetail> details = new ArrayList<>();
        if (request == null) {
            throw new ValidationFailedException("body", "must not be empty");
        }

        String title = trim(request.title());
        if (title == null || title.length() < 3 || title.length() > 120) {
            details.add(new ApiErrorDetail("title", "must be between 3 and 120 characters"));
        }

        String description = trim(request.description());
        if (description == null || description.isEmpty() || description.length() > 1000) {
            details.add(new ApiErrorDetail("description", "must be between 1 and 1000 characters"));
        }

        Category category = null;
        if (request.categoryId() == null) {
            details.add(new ApiErrorDetail("categoryId", "is required"));
        } else {
            category = categoryRepository.findById(request.categoryId()).orElse(null);
            if (category == null) {
                details.add(new ApiErrorDetail("categoryId", "must reference an existing category"));
            }
        }

        Difficulty difficulty = parseDifficulty(request.difficulty(), details);

        Integer prep = request.prepMinutes();
        Integer cook = request.cookMinutes();
        if (prep == null || prep < 0 || prep > 1440) {
            details.add(new ApiErrorDetail("prepMinutes", "must be between 0 and 1440"));
        }
        if (cook == null || cook < 0 || cook > 1440) {
            details.add(new ApiErrorDetail("cookMinutes", "must be between 0 and 1440"));
        }
        if (prep != null && cook != null && prep >= 0 && cook >= 0 && prep == 0 && cook == 0) {
            details.add(new ApiErrorDetail("cookMinutes", "prepMinutes and cookMinutes cannot both be 0"));
        }

        Integer servings = request.servings();
        if (servings == null || servings < 1 || servings > 100) {
            details.add(new ApiErrorDetail("servings", "must be between 1 and 100"));
        }

        String cookTip = trim(request.cookTip());
        if (cookTip != null && cookTip.isEmpty()) {
            cookTip = null;
        }
        if (cookTip != null && cookTip.length() > 500) {
            details.add(new ApiErrorDetail("cookTip", "must be at most 500 characters"));
        }

        String imageUrl = trim(request.imageUrl());
        if (imageUrl != null && imageUrl.isEmpty()) {
            imageUrl = null;
        }
        if (imageUrl != null) {
            if (imageUrl.length() > MAX_IMAGE_URL_LENGTH || !isValidHttpUrl(imageUrl)) {
                details.add(new ApiErrorDetail(
                        "imageUrl", "must be an absolute http or https URL up to 2048 characters"));
            }
        }

        RecipeStatus status = parseStatus(request.status(), requireStatus, details);

        List<Recipe.IngredientInput> ingredients = validateIngredients(request.ingredients(), details);
        List<String> steps = validateSteps(request.steps(), details);

        if (!details.isEmpty()) {
            throw new ValidationFailedException(details);
        }
        return new ValidatedRecipe(
                title,
                description,
                category,
                difficulty,
                prep,
                cook,
                servings,
                cookTip,
                imageUrl,
                status,
                ingredients,
                steps);
    }

    private Difficulty parseDifficulty(String raw, List<ApiErrorDetail> details) {
        if (raw == null || raw.isBlank()) {
            details.add(new ApiErrorDetail("difficulty", "must be EASY, MEDIUM, or HARD"));
            return null;
        }
        try {
            return Difficulty.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            details.add(new ApiErrorDetail("difficulty", "must be EASY, MEDIUM, or HARD"));
            return null;
        }
    }

    private RecipeStatus parseStatus(
            String raw, boolean requireStatus, List<ApiErrorDetail> details) {
        if (raw == null || raw.isBlank()) {
            if (requireStatus) {
                details.add(new ApiErrorDetail("status", "is required"));
                return null;
            }
            return RecipeStatus.DRAFT;
        }
        try {
            return RecipeStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            details.add(new ApiErrorDetail("status", "must be DRAFT or PUBLISHED"));
            return null;
        }
    }

    private List<Recipe.IngredientInput> validateIngredients(
            List<IngredientRequest> rawIngredients, List<ApiErrorDetail> details) {
        List<Recipe.IngredientInput> result = new ArrayList<>();
        if (rawIngredients == null || rawIngredients.isEmpty() || rawIngredients.size() > 50) {
            details.add(new ApiErrorDetail("ingredients", "must contain 1 to 50 ingredients"));
            return result;
        }
        for (int i = 0; i < rawIngredients.size(); i++) {
            IngredientRequest ingredient = rawIngredients.get(i);
            String prefix = "ingredients[" + i + "]";
            if (ingredient == null) {
                details.add(new ApiErrorDetail(prefix, "must not be null"));
                continue;
            }
            BigDecimal quantity = ingredient.quantity();
            if (quantity != null) {
                if (quantity.compareTo(BigDecimal.ZERO) <= 0
                        || quantity.compareTo(MAX_QUANTITY) > 0) {
                    details.add(new ApiErrorDetail(
                            prefix + ".quantity", "must be greater than 0 and at most 999999.99"));
                } else if (quantity.stripTrailingZeros().scale() > 2) {
                    details.add(new ApiErrorDetail(
                            prefix + ".quantity", "must have at most 2 decimal places"));
                }
            }
            String unit = trim(ingredient.unit());
            if (unit != null && unit.isEmpty()) {
                unit = null;
            }
            if (unit != null && unit.length() > 50) {
                details.add(new ApiErrorDetail(prefix + ".unit", "must be at most 50 characters"));
            }
            String item = trim(ingredient.item());
            if (item == null || item.isEmpty() || item.length() > 200) {
                details.add(new ApiErrorDetail(
                        prefix + ".item", "must be between 1 and 200 characters"));
            }
            result.add(new Recipe.IngredientInput(quantity, unit, item));
        }
        return result;
    }

    private List<String> validateSteps(List<String> rawSteps, List<ApiErrorDetail> details) {
        List<String> result = new ArrayList<>();
        if (rawSteps == null || rawSteps.isEmpty() || rawSteps.size() > 50) {
            details.add(new ApiErrorDetail("steps", "must contain 1 to 50 steps"));
            return result;
        }
        for (int i = 0; i < rawSteps.size(); i++) {
            String instruction = trim(rawSteps.get(i));
            if (instruction == null || instruction.isEmpty() || instruction.length() > 2000) {
                details.add(new ApiErrorDetail(
                        "steps[" + i + "]", "must be between 1 and 2000 characters"));
                continue;
            }
            result.add(instruction);
        }
        return result;
    }

    private boolean isValidHttpUrl(String value) {
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (scheme == null
                    || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return false;
            }
            return uri.isAbsolute()
                    && !uri.isOpaque()
                    && uri.getHost() != null
                    && !uri.getHost().isBlank();
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    public record ValidatedRecipe(
            String title,
            String description,
            Category category,
            Difficulty difficulty,
            int prepMinutes,
            int cookMinutes,
            int servings,
            String cookTip,
            String imageUrl,
            RecipeStatus status,
            List<Recipe.IngredientInput> ingredients,
            List<String> steps) {
    }

    public static Set<String> slugSet(List<Category> categories) {
        return categories.stream().map(Category::getSlug).collect(Collectors.toSet());
    }
}
