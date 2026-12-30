package com.recipehub.interaction;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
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
class FavoriteApiTests {

    private static final UUID RECIPE_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa1");
    private static final UUID RECIPE_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2");
    private static final UUID RECIPE_C = UUID.fromString("cccccccc-cccc-4ccc-8ccc-ccccccccccc3");
    private static final UUID MISSING = UUID.fromString("dddddddd-dddd-4ddd-8ddd-ddddddddddd4");
    private static final String INTERNAL_KEY = "test-internal-key";

    private static HttpServer server;
    private static final Map<String, String> SUMMARIES = new ConcurrentHashMap<>();
    private static final List<String> DELTA_CALLS = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean failSummaries;
    private static volatile boolean failDelta;
    private static volatile String lastInternalKey;
    private static volatile String lastRequestId;

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern DELTA_PATTERN = Pattern.compile("\"delta\"\\s*:\\s*(-?\\d+)");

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
    static void recipeServiceProperties(DynamicPropertyRegistry registry) throws IOException {
        if (server == null) {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/recipes", FavoriteApiTests::handleRecipeInternal);
            server.start();
        }
        registry.add("interaction.recipe-service.base-url",
                () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void handleRecipeInternal(HttpExchange exchange) throws IOException {
        lastInternalKey = exchange.getRequestHeaders().getFirst("X-Internal-Api-Key");
        lastRequestId = exchange.getRequestHeaders().getFirst("X-Request-Id");
        if (!INTERNAL_KEY.equals(lastInternalKey)) {
            respond(exchange, 401, "{}", true);
            return;
        }
        String path = exchange.getRequestURI().getPath();
        byte[] bodyBytes = exchange.getRequestBody().readAllBytes();
        String body = new String(bodyBytes, StandardCharsets.UTF_8);
        if (path.equals("/internal/recipes/summaries")) {
            if (failSummaries) {
                respond(exchange, 500, "{}", true);
                return;
            }
            List<String> recipes = new ArrayList<>();
            Matcher matcher = UUID_PATTERN.matcher(body);
            while (matcher.find()) {
                String summary = SUMMARIES.get(matcher.group());
                if (summary != null && !recipes.contains(summary)) {
                    recipes.add(summary);
                }
            }
            respond(exchange, 200, "{\"recipes\":[" + String.join(",", recipes) + "]}", true);
            return;
        }
        if (path.startsWith("/internal/recipes/") && path.endsWith("/favorite-count")) {
            if (failDelta) {
                respond(exchange, 500, "{}", true);
                return;
            }
            String[] segments = path.split("/");
            String recipeId = segments.length >= 4 ? segments[3] : "";
            Matcher matcher = DELTA_PATTERN.matcher(body);
            int delta = matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
            DELTA_CALLS.add(recipeId + ":" + delta);
            respond(exchange, 204, "", false);
            return;
        }
        respond(exchange, 404, "{}", true);
    }

    private static void respond(HttpExchange exchange, int status, String body, boolean json)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (json) {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
        }
        exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length);
        if (status != 204) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        } else {
            exchange.close();
        }
    }

    @BeforeEach
    void resetState() {
        jdbc.update("DELETE FROM favorites");
        SUMMARIES.clear();
        SUMMARIES.put(RECIPE_A.toString(), summaryJson(RECIPE_A, "Recipe A"));
        SUMMARIES.put(RECIPE_B.toString(), summaryJson(RECIPE_B, "Recipe B"));
        SUMMARIES.put(RECIPE_C.toString(), summaryJson(RECIPE_C, "Recipe C"));
        DELTA_CALLS.clear();
        failSummaries = false;
        failDelta = false;
        lastInternalKey = null;
        lastRequestId = null;
    }

    @Test
    void addRemoveAndStatusAreIdempotentScopedAndUseInternalClient() throws Exception {
        String user1 = TestJwtSupport.userToken(testKeys, UUID.randomUUID());
        String user2 = TestJwtSupport.userToken(testKeys, UUID.randomUUID());

        assertError(send(request("/api/v1/favorites").GET()), 401, "AUTHENTICATION_REQUIRED");
        assertError(send(request("/api/v1/favorites/" + RECIPE_A).PUT(
                HttpRequest.BodyPublishers.noBody())), 401, "AUTHENTICATION_REQUIRED");
        assertError(send(request("/api/v1/favorites/not-a-uuid")
                .header("Authorization", "Bearer " + user1)
                .PUT(HttpRequest.BodyPublishers.noBody())),
                400, "MALFORMED_REQUEST");

        HttpResponse<String> firstAdd = send(request("/api/v1/favorites/" + RECIPE_A)
                .header("Authorization", "Bearer " + user1)
                .PUT(HttpRequest.BodyPublishers.noBody()));
        assertThat(firstAdd.statusCode()).isEqualTo(204);
        assertThat(lastInternalKey).isEqualTo(INTERNAL_KEY);
        assertThat(lastRequestId).isNotBlank();
        assertThat(DELTA_CALLS).containsExactly(RECIPE_A + ":1");

        HttpResponse<String> duplicateAdd = send(request("/api/v1/favorites/" + RECIPE_A)
                .header("Authorization", "Bearer " + user1)
                .PUT(HttpRequest.BodyPublishers.noBody()));
        assertThat(duplicateAdd.statusCode()).isEqualTo(204);
        assertThat(DELTA_CALLS).containsExactly(RECIPE_A + ":1");

        assertError(send(request("/api/v1/favorites/" + MISSING)
                .header("Authorization", "Bearer " + user1)
                .PUT(HttpRequest.BodyPublishers.noBody())), 404, "RECIPE_NOT_FOUND");
        assertThat(DELTA_CALLS).containsExactly(RECIPE_A + ":1");

        HttpResponse<String> status = send(request(
                "/api/v1/favorites/status?recipeIds=" + RECIPE_A + "," + MISSING + "," + RECIPE_B)
                .header("Authorization", "Bearer " + user1)
                .GET());
        assertThat(status.statusCode()).isEqualTo(200);
        JsonNode statusJson = objectMapper.readTree(status.body());
        assertThat(statusJson.get("favoritedRecipeIds")).hasSize(1);
        assertThat(statusJson.get("favoritedRecipeIds").get(0).asString())
                .isEqualTo(RECIPE_A.toString());

        HttpResponse<String> otherStatus = send(request(
                "/api/v1/favorites/status?recipeIds=" + RECIPE_A)
                .header("Authorization", "Bearer " + user2)
                .GET());
        assertThat(objectMapper.readTree(otherStatus.body()).get("favoritedRecipeIds")).isEmpty();

        HttpResponse<String> otherAdd = send(request("/api/v1/favorites/" + RECIPE_A)
                .header("Authorization", "Bearer " + user2)
                .PUT(HttpRequest.BodyPublishers.noBody()));
        assertThat(otherAdd.statusCode()).isEqualTo(204);
        assertThat(DELTA_CALLS).containsExactly(RECIPE_A + ":1", RECIPE_A + ":1");

        HttpResponse<String> delete = send(request("/api/v1/favorites/" + RECIPE_A)
                .header("Authorization", "Bearer " + user1)
                .DELETE());
        assertThat(delete.statusCode()).isEqualTo(204);
        assertThat(DELTA_CALLS).containsExactly(
                RECIPE_A + ":1", RECIPE_A + ":1", RECIPE_A + ":-1");
        HttpResponse<String> deleteAgain = send(request("/api/v1/favorites/" + RECIPE_A)
                .header("Authorization", "Bearer " + user1)
                .DELETE());
        assertThat(deleteAgain.statusCode()).isEqualTo(204);
        assertThat(DELTA_CALLS).hasSize(3);

        HttpResponse<String> afterDelete = send(request(
                "/api/v1/favorites/status?recipeIds=" + RECIPE_A)
                .header("Authorization", "Bearer " + user1)
                .GET());
        assertThat(objectMapper.readTree(afterDelete.body()).get("favoritedRecipeIds")).isEmpty();

        assertValidation(send(request("/api/v1/favorites/status")
                .header("Authorization", "Bearer " + user1).GET()), "recipeIds");
        assertValidation(send(request("/api/v1/favorites/status?recipeIds=bad")
                .header("Authorization", "Bearer " + user1).GET()), "recipeIds");
        assertValidation(send(request("/api/v1/favorites/status?recipeIds=" + "a".repeat(101))
                .header("Authorization", "Bearer " + user1).GET()), "recipeIds");
    }

    @Test
    void listEnrichesPageCleansOrphansAndValidatesPagination() throws Exception {
        UUID user = UUID.randomUUID();
        String token = TestJwtSupport.userToken(testKeys, user);
        jdbc.update("""
                INSERT INTO favorites (user_id, recipe_id, created_at) VALUES
                    (?, ?, '2026-12-26T10:00:00Z'),
                    (?, ?, '2026-12-26T11:00:00Z'),
                    (?, ?, '2026-12-26T12:00:00Z')
                """, user, RECIPE_A, user, RECIPE_B, user, MISSING);

        HttpResponse<String> list = send(request("/api/v1/favorites?page=1&size=9")
                .header("Authorization", "Bearer " + token).GET());
        assertThat(list.statusCode()).as(list.body()).isEqualTo(200);
        JsonNode json = objectMapper.readTree(list.body());
        assertThat(json.get("page").asInt()).isEqualTo(1);
        assertThat(json.get("size").asInt()).isEqualTo(9);
        assertThat(json.get("totalElements").asInt()).isEqualTo(2);
        assertThat(json.get("totalPages").asInt()).isEqualTo(1);
        assertThat(json.get("content")).hasSize(2);
        JsonNode newest = json.get("content").get(0);
        assertThat(newest.get("recipeId").asString()).isEqualTo(RECIPE_B.toString());
        assertThat(newest.get("favoritedAt").asString()).startsWith("2026-12-26T11:00:00");
        assertThat(newest.get("recipe").get("title").asString()).isEqualTo("Recipe B");
        assertThat(newest.get("recipe").get("category").get("slug").asString()).isEqualTo("dinner");
        assertThat(newest.get("recipe").get("author").get("displayName").asString())
                .isEqualTo("Known Cook");
        assertThat(json.get("content").get(1).get("recipeId").asString())
                .isEqualTo(RECIPE_A.toString());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM favorites WHERE user_id = ? AND recipe_id = ?",
                Integer.class, user, MISSING)).isZero();

        HttpResponse<String> page2 = send(request("/api/v1/favorites?page=2&size=1")
                .header("Authorization", "Bearer " + token).GET());
        JsonNode page2Json = objectMapper.readTree(page2.body());
        assertThat(page2Json.get("page").asInt()).isEqualTo(2);
        assertThat(page2Json.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page2Json.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page2Json.get("content")).hasSize(1);
        assertThat(page2Json.get("content").get(0).get("recipeId").asString())
                .isEqualTo(RECIPE_A.toString());

        HttpResponse<String> outOfRange = send(request("/api/v1/favorites?page=99")
                .header("Authorization", "Bearer " + token).GET());
        assertThat(objectMapper.readTree(outOfRange.body()).get("content")).isEmpty();

        String otherToken = TestJwtSupport.userToken(testKeys, UUID.randomUUID());
        HttpResponse<String> otherList = send(request("/api/v1/favorites")
                .header("Authorization", "Bearer " + otherToken).GET());
        assertThat(objectMapper.readTree(otherList.body()).get("content")).isEmpty();

        assertValidation(send(request("/api/v1/favorites?page=0")
                .header("Authorization", "Bearer " + token).GET()), "page");
        assertValidation(send(request("/api/v1/favorites?size=51")
                .header("Authorization", "Bearer " + token).GET()), "size");
        assertValidation(send(request("/api/v1/favorites?page=x")
                .header("Authorization", "Bearer " + token).GET()), "page");
    }

    @Test
    void dependencyFailuresMapTo503AndDeltaFailuresAreBestEffort() throws Exception {
        UUID user = UUID.randomUUID();
        String token = TestJwtSupport.userToken(testKeys, user);
        jdbc.update("INSERT INTO favorites (user_id, recipe_id) VALUES (?, ?)", user, RECIPE_A);

        failSummaries = true;
        assertError(send(request("/api/v1/favorites")
                .header("Authorization", "Bearer " + token).GET()),
                503, "DEPENDENCY_UNAVAILABLE");
        assertError(send(request("/api/v1/favorites/" + RECIPE_A)
                .header("Authorization", "Bearer " + token)
                .PUT(HttpRequest.BodyPublishers.noBody())),
                503, "DEPENDENCY_UNAVAILABLE");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM favorites WHERE user_id = ? AND recipe_id = ?",
                Integer.class, user, RECIPE_A)).isEqualTo(1);

        failSummaries = false;
        failDelta = true;
        HttpResponse<String> addB = send(request("/api/v1/favorites/" + RECIPE_B)
                .header("Authorization", "Bearer " + token)
                .PUT(HttpRequest.BodyPublishers.noBody()));
        assertThat(addB.statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM favorites WHERE user_id = ? AND recipe_id = ?",
                Integer.class, user, RECIPE_B)).isEqualTo(1);
        HttpResponse<String> deleteB = send(request("/api/v1/favorites/" + RECIPE_B)
                .header("Authorization", "Bearer " + token).DELETE());
        assertThat(deleteB.statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM favorites WHERE user_id = ? AND recipe_id = ?",
                Integer.class, user, RECIPE_B)).isZero();
    }

    private String summaryJson(UUID id, String title) {
        String timestamp = "2026-12-20T10:00:00Z";
        return """
                {
                  "id":"%s",
                  "title":"%s",
                  "description":"A published recipe.",
                  "category":{"id":"00000000-0000-4000-8000-000000000003","name":"Dinner","slug":"dinner"},
                  "difficulty":"EASY",
                  "prepMinutes":10,
                  "cookMinutes":15,
                  "totalMinutes":25,
                  "servings":2,
                  "imageUrl":null,
                  "status":"PUBLISHED",
                  "author":{"id":"11111111-1111-4111-8111-111111111111","displayName":"Known Cook","avatarUrl":null},
                  "favoriteCount":4,
                  "publishedAt":"%s",
                  "updatedAt":"%s"
                }
                """.formatted(id, title, timestamp, timestamp);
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
        JsonNode json = objectMapper.readTree(response.body());
        List<String> fields = json.get("details").findValuesAsString("field");
        assertThat(fields).as(response.body()).contains(field);
    }
}
