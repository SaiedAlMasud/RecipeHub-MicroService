package com.recipehub.auth;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@Tag("integration")
class InternalUsersTests {

    private static final String KEY = "test-internal-key";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearData() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
    }

    @Test
    void returnsRequestedExistingSummariesInInputOrderWithoutPrivateFields() throws Exception {
        UUID first = insertUser("First Cook", "https://example.com/first.png");
        UUID second = insertUser("Second Cook", null);
        UUID missing = UUID.randomUUID();

        String ids = first + "," + missing + "," + second + "," + first;
        HttpResponse<String> response = send(ids, KEY);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        JsonNode json = objectMapper.readTree(response.body());
        JsonNode users = json.get("users");
        assertThat(users.isArray()).isTrue();
        assertThat(users).hasSize(2);
        assertThat(users.get(0).get("id").asString()).isEqualTo(first.toString());
        assertThat(users.get(0).get("displayName").asString()).isEqualTo("First Cook");
        assertThat(users.get(0).get("avatarUrl").asString()).isEqualTo("https://example.com/first.png");
        assertThat(users.get(1).get("id").asString()).isEqualTo(second.toString());
        assertThat(users.get(1).get("displayName").asString()).isEqualTo("Second Cook");
        assertThat(users.get(1).get("avatarUrl").isNull()).isTrue();
        assertThat(users.get(0).has("email")).isFalse();
        assertThat(users.get(0).has("roles")).isFalse();
        assertThat(users.get(0).has("password")).isFalse();
        assertThat(response.body()).doesNotContain("first@example.com");
        assertThat(response.body()).doesNotContain("password_hash");
        assertThat(response.body()).doesNotContain("display_name");
    }

    @Test
    void rejectsMissingWrongDuplicateAndAbsentKeyWithoutCallingController() throws Exception {
        UUID id = insertUser("Protected Cook", null);

        HttpResponse<String> missing = send(id.toString(), null);
        assertInternalUnauthorized(missing);

        HttpResponse<String> wrong = send(id.toString(), "wrong-key");
        assertInternalUnauthorized(wrong);

        HttpResponse<String> blank = send(id.toString(), "");
        assertInternalUnauthorized(blank);

        HttpRequest duplicate = HttpRequest.newBuilder()
                .uri(uri(id.toString()))
                .header("X-Internal-Api-Key", KEY)
                .header("X-Internal-Api-Key", KEY)
                .GET()
                .build();
        HttpResponse<String> duplicateResponse = client.send(
                duplicate, HttpResponse.BodyHandlers.ofString());
        assertInternalUnauthorized(duplicateResponse);
    }

    @Test
    void rejectsMissingBlankMalformedAndTooManyIdsWithValidationEnvelope() throws Exception {
        HttpResponse<String> missing = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(base() + "/internal/users"))
                        .header("X-Internal-Api-Key", KEY)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertValidation(missing, "ids");

        assertValidation(send("", KEY), "ids");
        assertValidation(send("not-a-uuid", KEY), "ids");
        assertValidation(send(" , ", KEY), "ids");

        StringBuilder tooMany = new StringBuilder();
        for (int i = 0; i < 101; i++) {
            if (i > 0) {
                tooMany.append(',');
            }
            tooMany.append(UUID.randomUUID());
        }
        assertValidation(send(tooMany.toString(), KEY), "ids");
    }

    private UUID insertUser(String displayName, String avatarUrl) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, email, password_hash, display_name, avatar_url)
                VALUES (?, ?, ?, ?, ?)
                """,
                id,
                id + "@example.com",
                "$2a$12$abcdefghijklmnopqrstuuuuuuuuuuuuuuuuuuuuuuuuuuuuuuuuu",
                displayName,
                avatarUrl);
        return id;
    }

    private HttpResponse<String> send(String ids, String key) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri(ids))
                .GET();
        if (key != null) {
            builder.header("X-Internal-Api-Key", key);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String ids) {
        return URI.create(base() + "/internal/users?ids="
                + URLEncoder.encode(ids, StandardCharsets.UTF_8));
    }

    private String base() {
        return "http://127.0.0.1:" + port;
    }

    private void assertInternalUnauthorized(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = objectMapper.readTree(response.body());
        assertThat(json.get("status").asInt()).isEqualTo(401);
        assertThat(json.get("code").asString()).isEqualTo("INTERNAL_UNAUTHORIZED");
        assertThat(json.get("message").asString()).isEqualTo("Internal authentication required");
        assertThat(json.get("path").asString()).isEqualTo("/internal/users");
        assertThat(json.get("requestId").asString()).isNotBlank();
        assertThat(json.get("timestamp").asString()).isNotBlank();
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
    }

    private void assertValidation(HttpResponse<String> response, String field) throws Exception {
        assertThat(response.statusCode()).isEqualTo(400);
        JsonNode json = objectMapper.readTree(response.body());
        assertThat(json.get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(json.get("details").get(0).get("field").asString()).isEqualTo(field);
    }
}
