package com.recipehub.recipe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class})
@Tag("integration")
class RecipeApiTests {

    private static final String DINNER_ID = "00000000-0000-4000-8000-000000000003";
    private static final String BREAKFAST_ID = "00000000-0000-4000-8000-000000000001";
    private static final String SEEDED_ILISH = "10000000-0000-4000-8000-000000000001";
    private static final String SEEDED_OATS = "10000000-0000-4000-8000-000000000002";
    private static final String SEEDED_LENTIL = "10000000-0000-4000-8000-000000000003";
    private static final String SEEDED_CAKE = "10000000-0000-4000-8000-000000000004";
    private static final String INTERNAL_KEY = "test-internal-key";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TestJwtSupport.TestKeyMaterial testKeys;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void authServiceUnavailable(DynamicPropertyRegistry registry) {
        registry.add("recipe.auth-service.base-url", () -> "http://127.0.0.1:1");
    }

    @BeforeEach
    void removeCreatedRecipes() {
        jdbc.update("""
                DELETE FROM recipes
                WHERE id NOT IN (
                    '10000000-0000-4000-8000-000000000001',
                    '10000000-0000-4000-8000-000000000002',
                    '10000000-0000-4000-8000-000000000003',
                    '10000000-0000-4000-8000-000000000004')
                """);
        jdbc.update("UPDATE recipes SET favorite_count = CASE id "
                + "WHEN '10000000-0000-4000-8000-000000000001' THEN 18 "
                + "WHEN '10000000-0000-4000-8000-000000000002' THEN 12 "
                + "WHEN '10000000-0000-4000-8000-000000000003' THEN 7 "
                + "WHEN '10000000-0000-4000-8000-000000000004' THEN 3 END");
    }

    @Test
    void homeAndCategoriesReturnSeededContentInDisplayOrder() throws Exception {
        HttpResponse<String> home = send(request("/api/v1/home").GET());
        assertThat(home.statusCode()).isEqualTo(200);
        JsonNode homeJson = objectMapper.readTree(home.body());
        assertThat(homeJson.get("categories")).hasSize(5);
        assertThat(homeJson.get("categories").get(0).get("name").asString()).isEqualTo("Breakfast");
        assertThat(homeJson.get("categories").get(0).get("sortOrder").asInt()).isEqualTo(1);
        assertThat(homeJson.get("featured")).hasSize(4);
        assertThat(homeJson.get("featured").get(0).get("title").asString()).isEqualTo("Shorshe Ilish");
        assertThat(homeJson.get("featured").get(0).get("totalMinutes").asInt()).isEqualTo(40);
        assertThat(homeJson.get("featured").get(0).get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(homeJson.get("featured").get(0).get("author").get("displayName").asString())
                .isEqualTo("Unknown cook");
        assertThat(homeJson.get("featured").get(0).get("author").get("avatarUrl").isNull()).isTrue();
        assertThat(homeJson.get("popular").get(0).get("title").asString()).isEqualTo("Shorshe Ilish");

        HttpResponse<String> categories = send(request("/api/v1/categories").GET());
        assertThat(categories.statusCode()).isEqualTo(200);
        JsonNode categoryJson = objectMapper.readTree(categories.body());
        assertThat(categoryJson).hasSize(5);
        assertThat(categoryJson.get(4).get("slug").asString()).isEqualTo("vegetarian");
        assertThat(categoryJson.get(4).get("sortOrder").asInt()).isEqualTo(5);

        HttpResponse<String> invalidBearer = send(request("/api/v1/home")
                .header("Authorization", "Bearer not-a-jwt")
                .GET());
        assertError(invalidBearer, 401, "INVALID_TOKEN");
    }

    @Test
    void browseSupportsSearchFiltersSortingPaginationAndValidation() throws Exception {
        JsonNode all = json(send(request("/api/v1/recipes?sort=quickest").GET()));
        assertThat(all.get("page").asInt()).isEqualTo(1);
        assertThat(all.get("size").asInt()).isEqualTo(9);
        assertThat(all.get("totalElements").asInt()).isEqualTo(4);
        assertThat(all.get("totalPages").asInt()).isEqualTo(1);
        assertThat(all.get("content").get(0).get("title").asString()).isEqualTo("Masala Chai Oats");
        assertThat(all.get("content").get(1).get("title").asString())
                .isEqualTo("Roasted Tomato Lentil Bowl");
        assertThat(all.get("content").get(2).get("title").asString()).isEqualTo("Shorshe Ilish");
        assertThat(all.get("content").get(3).get("title").asString()).isEqualTo("Date and Cardamom Cake");

        JsonNode byTitle = json(send(request("/api/v1/recipes?q=%20shorshe%20").GET()));
        assertThat(byTitle.get("content")).hasSize(1);
        assertThat(byTitle.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_ILISH);

        JsonNode byIngredient = json(send(request("/api/v1/recipes?q=cardamom").GET()));
        assertThat(byIngredient.get("content")).hasSize(2);

        JsonNode dinner = json(send(request("/api/v1/recipes?category=dinner").GET()));
        assertThat(dinner.get("content")).hasSize(1);
        assertThat(dinner.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_ILISH);

        JsonNode commaCategories = json(send(request("/api/v1/recipes?category=breakfast,dinner").GET()));
        assertThat(commaCategories.get("content")).hasSize(2);
        JsonNode repeatedCategories = json(send(request(
                "/api/v1/recipes?category=breakfast&category=dinner").GET()));
        assertThat(repeatedCategories.get("content")).hasSize(2);
        JsonNode lunch = json(send(request("/api/v1/recipes?category=lunch").GET()));
        assertThat(lunch.get("content")).isEmpty();

        JsonNode hard = json(send(request("/api/v1/recipes?difficulty=HARD").GET()));
        assertThat(hard.get("content")).hasSize(1);
        assertThat(hard.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_CAKE);
        JsonNode easyOrHard = json(send(request("/api/v1/recipes?difficulty=EASY,HARD").GET()));
        assertThat(easyOrHard.get("content")).hasSize(3);

        JsonNode under30 = json(send(request("/api/v1/recipes?cookTime=under30").GET()));
        assertThat(under30.get("content")).hasSize(1);
        assertThat(under30.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_OATS);
        JsonNode thirtyToSixty = json(send(request("/api/v1/recipes?cookTime=30to60").GET()));
        assertThat(thirtyToSixty.get("content")).hasSize(2);
        JsonNode over60 = json(send(request("/api/v1/recipes?cookTime=over60").GET()));
        assertThat(over60.get("content")).hasSize(1);
        assertThat(over60.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_CAKE);

        JsonNode popular = json(send(request("/api/v1/recipes?sort=popular").GET()));
        assertThat(popular.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_ILISH);

        JsonNode pageTwo = json(send(request("/api/v1/recipes?sort=quickest&page=2&size=2").GET()));
        assertThat(pageTwo.get("page").asInt()).isEqualTo(2);
        assertThat(pageTwo.get("size").asInt()).isEqualTo(2);
        assertThat(pageTwo.get("totalElements").asInt()).isEqualTo(4);
        assertThat(pageTwo.get("totalPages").asInt()).isEqualTo(2);
        assertThat(pageTwo.get("content")).hasSize(2);
        assertThat(pageTwo.get("content").get(0).get("id").asString()).isEqualTo(SEEDED_ILISH);
        assertThat(pageTwo.get("content").get(1).get("id").asString()).isEqualTo(SEEDED_CAKE);

        JsonNode outOfRange = json(send(request("/api/v1/recipes?page=99").GET()));
        assertThat(outOfRange.get("content")).isEmpty();
        assertThat(outOfRange.get("totalElements").asInt()).isEqualTo(4);

        JsonNode unknownParam = json(send(request("/api/v1/recipes?future=value").GET()));
        assertThat(unknownParam.get("content")).hasSize(4);

        assertValidation(send(request("/api/v1/recipes?page=0").GET()), "page");
        assertValidation(send(request("/api/v1/recipes?page=abc").GET()), "page");
        assertValidation(send(request("/api/v1/recipes?size=51").GET()), "size");
        assertValidation(send(request("/api/v1/recipes?sort=oldest").GET()), "sort");
        assertValidation(send(request("/api/v1/recipes?category=unknown").GET()), "category");
        assertValidation(send(request("/api/v1/recipes?difficulty=EXTREME").GET()), "difficulty");
        assertValidation(send(request("/api/v1/recipes?cookTime=2hours").GET()), "cookTime");
        assertValidation(send(request("/api/v1/recipes?q=" + "a".repeat(101)).GET()), "q");
    }

    @Test
    void createDraftPublishUpdateVisibilityAndOwnershipRules() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        String ownerToken = TestJwtSupport.userToken(testKeys, owner);
        String otherToken = TestJwtSupport.userToken(testKeys, other);

        HttpResponse<String> created = send(request("/api/v1/recipes")
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(recipeBody(
                        null, "Shorshe Ilish", "MEDIUM", 15, 25, 4,
                        List.of(ingredient(4, null, "hilsa steaks"), ingredient(3, "tbsp", "mustard seeds")),
                        List.of("Steam gently until cooked.")))));
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode createdJson = objectMapper.readTree(created.body());
        String id = createdJson.get("id").asString();
        assertThat(created.headers().firstValue("Location")).hasValue("/api/v1/recipes/" + id);
        assertThat(createdJson.get("status").asString()).isEqualTo("DRAFT");
        assertThat(createdJson.get("publishedAt").isNull()).isTrue();
        assertThat(createdJson.get("totalMinutes").asInt()).isEqualTo(40);
        assertThat(createdJson.get("ingredients")).hasSize(2);
        assertThat(createdJson.get("ingredients").get(0).get("position").asInt()).isEqualTo(1);
        assertThat(createdJson.get("ingredients").get(1).get("position").asInt()).isEqualTo(2);
        assertThat(createdJson.get("steps").get(0).get("position").asInt()).isEqualTo(1);
        assertThat(createdJson.get("category").get("slug").asString()).isEqualTo("dinner");
        assertThat(createdJson.get("author").get("id").asString()).isEqualTo(owner.toString());
        assertThat(createdJson.get("author").get("displayName").asString()).isEqualTo("Unknown cook");

        assertError(send(request("/api/v1/recipes/" + id).GET()), 404, "RESOURCE_NOT_FOUND");
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + otherToken).GET()), 404, "RESOURCE_NOT_FOUND");
        HttpResponse<String> ownerDraft = send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken).GET());
        assertThat(ownerDraft.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(ownerDraft.body()).get("cookTip").asString())
                .isEqualTo("Keep it simple.");

        JsonNode publicList = json(send(request("/api/v1/recipes?size=50").GET()));
        assertThat(publicList.get("content").findValuesAsString("id")).doesNotContain(id);
        JsonNode mine = json(send(request("/api/v1/recipes/mine")
                .header("Authorization", "Bearer " + ownerToken).GET()));
        assertThat(mine.get("content")).hasSize(1);
        assertThat(mine.get("content").get(0).get("id").asString()).isEqualTo(id);
        assertThat(mine.get("content").get(0).get("status").asString()).isEqualTo("DRAFT");
        JsonNode draftOnly = json(send(request("/api/v1/recipes/mine?status=DRAFT&sort=title")
                .header("Authorization", "Bearer " + ownerToken).GET()));
        assertThat(draftOnly.get("content")).hasSize(1);
        JsonNode publishedOnly = json(send(request("/api/v1/recipes/mine?status=PUBLISHED")
                .header("Authorization", "Bearer " + ownerToken).GET()));
        assertThat(publishedOnly.get("content")).isEmpty();
        JsonNode otherMine = json(send(request("/api/v1/recipes/mine")
                .header("Authorization", "Bearer " + otherToken).GET()));
        assertThat(otherMine.get("content")).isEmpty();
        assertError(send(request("/api/v1/recipes/mine").GET()), 401, "AUTHENTICATION_REQUIRED");
        assertValidation(send(request("/api/v1/recipes/mine?sort=popular")
                .header("Authorization", "Bearer " + ownerToken).GET()), "sort");

        HttpResponse<String> published = send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(recipeBody(
                        "PUBLISHED", "Shorshe Ilish Updated", "HARD", 10, 20, 2,
                        List.of(ingredient(1.5, "tsp", "turmeric")),
                        List.of("Blend the mustard.", "Simmer the fish.")))));
        assertThat(published.statusCode()).isEqualTo(200);
        JsonNode publishedJson = objectMapper.readTree(published.body());
        assertThat(publishedJson.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(publishedJson.get("publishedAt").isNull()).isFalse();
        String firstPublishedAt = publishedJson.get("publishedAt").asString();
        assertThat(publishedJson.get("title").asString()).isEqualTo("Shorshe Ilish Updated");
        assertThat(publishedJson.get("ingredients")).hasSize(1);
        assertThat(publishedJson.get("ingredients").get(0).get("item").asString()).isEqualTo("turmeric");
        assertThat(publishedJson.get("steps")).hasSize(2);
        assertThat(publishedJson.get("totalMinutes").asInt()).isEqualTo(30);

        assertThat(send(request("/api/v1/recipes/" + id).GET()).statusCode()).isEqualTo(200);
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + otherToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(recipeBody(
                        "DRAFT", "Other Edit", "EASY", 1, 1, 1,
                        List.of(ingredient(1, null, "x")), List.of("Do it."))))),
                403, "FORBIDDEN");
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + otherToken).DELETE()),
                403, "FORBIDDEN");

        HttpResponse<String> unpublished = send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(recipeBody(
                        "DRAFT", "Shorshe Ilish Updated", "HARD", 10, 20, 2,
                        List.of(ingredient(1.5, "tsp", "turmeric")),
                        List.of("Blend the mustard.")))));
        assertThat(unpublished.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(unpublished.body()).get("publishedAt").asString())
                .isEqualTo(firstPublishedAt);
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + otherToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(recipeBody(
                        "PUBLISHED", "Other Edit", "EASY", 1, 1, 1,
                        List.of(ingredient(1, null, "x")), List.of("Do it."))))),
                404, "RESOURCE_NOT_FOUND");
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + otherToken).DELETE()),
                404, "RESOURCE_NOT_FOUND");

        String missingId = UUID.randomUUID().toString();
        assertError(send(request("/api/v1/recipes/" + missingId).GET()), 404, "RESOURCE_NOT_FOUND");
        assertError(send(request("/api/v1/recipes/not-a-uuid").GET()), 400, "MALFORMED_REQUEST");
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken).DELETE()), 204, null);
        assertThat(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken).DELETE()).statusCode()).isEqualTo(204);
        assertError(send(request("/api/v1/recipes/" + id).GET()), 404, "RESOURCE_NOT_FOUND");
        assertThat(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken).DELETE()).statusCode()).isEqualTo(204);
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(recipeBody(
                        "PUBLISHED", "Deleted Edit", "EASY", 1, 1, 1,
                        List.of(ingredient(1, null, "x")), List.of("Do it."))))),
                404, "RESOURCE_NOT_FOUND");
        assertError(send(request("/api/v1/recipes/" + id)
                .header("Authorization", "Bearer " + otherToken).DELETE()),
                404, "RESOURCE_NOT_FOUND");
    }

    @Test
    void createValidatesStrictBodyAndReturnsFieldDetails() throws Exception {
        UUID owner = UUID.randomUUID();
        String ownerToken = TestJwtSupport.userToken(testKeys, owner);
        assertError(send(request("/api/v1/recipes")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(recipeBody(
                        "DRAFT", "Valid Title", "EASY", 1, 1, 1,
                        List.of(ingredient(1, null, "x")), List.of("Do it."))))),
                401, "AUTHENTICATION_REQUIRED");

        HttpResponse<String> invalid = send(request("/api/v1/recipes")
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "title": "ab",
                          "description": "",
                          "categoryId": "00000000-0000-4000-8000-000000000099",
                          "difficulty": "EXTREME",
                          "prepMinutes": 0,
                          "cookMinutes": 0,
                          "servings": 101,
                          "cookTip": "%s",
                          "imageUrl": "ftp://example.com/a.png",
                          "status": "ARCHIVED",
                          "ingredients": [],
                          "steps": []
                        }
                        """.formatted("x".repeat(501)))));
        assertThat(invalid.statusCode()).isEqualTo(400);
        JsonNode error = objectMapper.readTree(invalid.body());
        assertThat(error.get("code").asString()).isEqualTo("VALIDATION_FAILED");
        List<String> fields = error.get("details").findValuesAsString("field");
        assertThat(fields).contains(
                "title", "description", "categoryId", "difficulty",
                "cookMinutes", "servings", "cookTip", "imageUrl", "status",
                "ingredients", "steps");

        HttpResponse<String> badIngredient = send(request("/api/v1/recipes")
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "title": "Valid Title",
                          "description": "Valid description",
                          "categoryId": "%s",
                          "difficulty": "EASY",
                          "prepMinutes": 1,
                          "cookMinutes": 1,
                          "servings": 2,
                          "status": "DRAFT",
                          "ingredients": [
                            {"quantity": 1.234, "unit": "%s", "item": ""}
                          ],
                          "steps": ["%s"]
                        }
                        """.formatted(DINNER_ID, "u".repeat(51), "s".repeat(2001)))));
        assertValidation(badIngredient, "ingredients[0].quantity");
        assertValidationField(badIngredient, "ingredients[0].unit");
        assertValidationField(badIngredient, "ingredients[0].item");
        assertValidationField(badIngredient, "steps[0]");

        HttpResponse<String> unknownField = send(request("/api/v1/recipes")
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "title": "Valid Title",
                          "description": "Valid description",
                          "categoryId": "%s",
                          "difficulty": "EASY",
                          "prepMinutes": 1,
                          "cookMinutes": 1,
                          "servings": 2,
                          "status": "DRAFT",
                          "unknown": true,
                          "ingredients": [{"quantity": 1, "unit": null, "item": "salt"}],
                          "steps": ["Do it."]
                        }
                        """.formatted(BREAKFAST_ID))));
        assertError(unknownField, 400, "MALFORMED_REQUEST");

        HttpResponse<String> updateMissingStatus = send(request("/api/v1/recipes/" + SEEDED_ILISH)
                .header("Authorization", "Bearer " + ownerToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(recipeBody(
                        null, "Title", "EASY", 1, 1, 1,
                        List.of(ingredient(1, null, "x")), List.of("Do it.")))));
        assertError(updateMissingStatus, 403, "FORBIDDEN");
    }

    @Test
    void internalEndpointsRequireKeyValidateInputAndUpdateFavoriteCount() throws Exception {
        assertInternalUnauthorized(send(request("/internal/recipes/summaries")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"recipeIds\":[\"" + SEEDED_ILISH + "\"]}"))));
        assertInternalUnauthorized(send(request("/internal/recipes/" + SEEDED_ILISH + "/favorite-count")
                .header("X-Internal-Api-Key", "wrong")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"delta\":1}"))));

        HttpResponse<String> summaries = send(request("/internal/recipes/summaries")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"recipeIds":["%s","%s","00000000-0000-4000-8000-000000000099","%s"]}
                        """.formatted(SEEDED_ILISH, SEEDED_CAKE, SEEDED_ILISH))));
        assertThat(summaries.statusCode()).isEqualTo(200);
        JsonNode recipes = objectMapper.readTree(summaries.body()).get("recipes");
        assertThat(recipes).hasSize(2);
        assertThat(recipes.get(0).get("id").asString()).isEqualTo(SEEDED_ILISH);
        assertThat(recipes.get(1).get("id").asString()).isEqualTo(SEEDED_CAKE);
        assertThat(recipes.get(0).get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(recipes.get(0).get("author").get("displayName").asString()).isEqualTo("Unknown cook");

        assertValidation(send(request("/internal/recipes/summaries")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"recipeIds\":[]}"))), "recipeIds");
        assertValidation(send(request("/internal/recipes/summaries")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"recipeIds\":[\"bad\"]}"))), "recipeIds");

        HttpResponse<String> increment = send(request(
                "/internal/recipes/" + SEEDED_ILISH + "/favorite-count")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"delta\":1}")));
        assertThat(increment.statusCode()).isEqualTo(204);
        assertThat(json(send(request("/api/v1/recipes/" + SEEDED_ILISH).GET()))
                .get("favoriteCount").asInt()).isEqualTo(19);

        HttpResponse<String> decrement = send(request(
                "/internal/recipes/" + SEEDED_ILISH + "/favorite-count")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"delta\":-1}")));
        assertThat(decrement.statusCode()).isEqualTo(204);
        assertThat(json(send(request("/api/v1/recipes/" + SEEDED_ILISH).GET()))
                .get("favoriteCount").asInt()).isEqualTo(18);

        assertValidation(send(request("/internal/recipes/" + SEEDED_ILISH + "/favorite-count")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"delta\":2}"))), "delta");
        assertError(send(request("/internal/recipes/" + UUID.randomUUID() + "/favorite-count")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"delta\":1}"))),
                404, "RESOURCE_NOT_FOUND");

        jdbc.update("UPDATE recipes SET favorite_count = 0 WHERE id = ?", UUID.fromString(SEEDED_OATS));
        HttpResponse<String> floor = send(request(
                "/internal/recipes/" + SEEDED_OATS + "/favorite-count")
                .header("X-Internal-Api-Key", INTERNAL_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"delta\":-1}")));
        assertThat(floor.statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject(
                "SELECT favorite_count FROM recipes WHERE id = ?",
                Integer.class, UUID.fromString(SEEDED_OATS))).isEqualTo(0);
    }

    private String recipeBody(
            String status,
            String title,
            String difficulty,
            int prep,
            int cook,
            int servings,
            List<String> ingredients,
            List<String> steps) {
        String statusJson = status == null ? "" : "\"status\":\"" + status + "\",";
        return """
                {
                  "title": "%s",
                  "description": "A carefully written recipe description.",
                  "categoryId": "%s",
                  "difficulty": "%s",
                  "prepMinutes": %d,
                  "cookMinutes": %d,
                  "servings": %d,
                  "cookTip": "Keep it simple.",
                  "imageUrl": null,
                  %s
                  "ingredients": [%s],
                  "steps": [%s]
                }
                """.formatted(
                title,
                DINNER_ID,
                difficulty,
                prep,
                cook,
                servings,
                statusJson,
                String.join(",", ingredients),
                steps.stream().map(step -> "\"" + step + "\"").toList().stream()
                        .collect(java.util.stream.Collectors.joining(",")));
    }

    private String ingredient(double quantity, String unit, String item) {
        String unitJson = unit == null ? "null" : "\"" + unit + "\"";
        return "{\"quantity\":" + quantity + ",\"unit\":" + unitJson + ",\"item\":\"" + item + "\"}";
    }

    private JsonNode json(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return objectMapper.readTree(response.body());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertError(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        if (code == null) {
            return;
        }
        JsonNode json = objectMapper.readTree(response.body());
        assertThat(json.get("status").asInt()).isEqualTo(status);
        assertThat(json.get("code").asString()).isEqualTo(code);
        assertThat(json.get("message").asString()).isNotBlank();
        assertThat(json.get("path").asString()).isNotBlank();
        assertThat(json.get("requestId").asString()).isNotBlank();
        assertThat(json.get("timestamp").asString()).isNotBlank();
    }

    private void assertValidation(HttpResponse<String> response, String field) throws Exception {
        assertError(response, 400, "VALIDATION_FAILED");
        assertValidationField(response, field);
    }

    private void assertValidationField(HttpResponse<String> response, String field) throws Exception {
        JsonNode json = objectMapper.readTree(response.body());
        List<String> fields = json.get("details").findValuesAsString("field");
        assertThat(fields).as(response.body()).contains(field);
    }

    private void assertInternalUnauthorized(HttpResponse<String> response) throws Exception {
        assertError(response, 401, "INTERNAL_UNAUTHORIZED");
    }
}
