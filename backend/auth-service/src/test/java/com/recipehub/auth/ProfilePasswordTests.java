package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.recipehub.auth.security.SecurityTestConfig;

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
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class, SecurityTestConfig.class})
@Tag("integration")
class ProfilePasswordTests {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String PASSWORD = "correct horse battery";
    private static final String NEW_PASSWORD = "another strong phrase";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearAuthData() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
    }

    @Test
    void getProfileUsesJwtSubjectOnlyAndDoesNotLeakSecrets() throws Exception {
        Account first = register("first-" + UUID.randomUUID() + "@example.com");
        Account second = register("second-" + UUID.randomUUID() + "@example.com");

        HttpResponse<String> firstResponse = send(get("/api/v1/users/me", first.accessToken()));
        assertThat(firstResponse.statusCode()).isEqualTo(200);
        assertThat(firstResponse.headers().firstValue("Cache-Control")).hasValueSatisfying(
                value -> assertThat(value).contains("no-store"));
        JsonNode json = objectMapper.readTree(firstResponse.body());
        assertThat(json.get("id").asString()).isEqualTo(first.userId().toString());
        assertThat(json.get("email").asString()).isEqualTo(first.email());
        assertThat(json.get("displayName").asString()).isEqualTo("Profile User");
        assertThat(json.get("roles").get(0).asString()).isEqualTo("ROLE_USER");
        assertThat(json.has("password")).isFalse();
        assertThat(json.has("passwordHash")).isFalse();
        assertThat(firstResponse.body())
                .doesNotContain(PASSWORD)
                .doesNotContain(passwordHashOf(first.userId()));

        HttpResponse<String> secondResponse = send(get("/api/v1/users/me", second.accessToken()));
        assertThat(secondResponse.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(secondResponse.body()).get("id").asString())
                .isEqualTo(second.userId().toString());

        HttpResponse<String> unauthenticated = send(HttpRequest.newBuilder()
                .uri(URI.create(base() + "/api/v1/users/me")).GET());
        assertThat(unauthenticated.statusCode()).isEqualTo(401);
        assertThat(unauthenticated.body()).contains("\"code\":\"AUTHENTICATION_REQUIRED\"");
    }

    @Test
    void patchPreservesOmittedFieldsAndSupportsExplicitAvatarClear() throws Exception {
        Account account = register("patch-" + UUID.randomUUID() + "@example.com");
        String avatar = "https://example.com/avatar.png";

        HttpResponse<String> setBoth = patch(account, """
                {"displayName":"  New Name  ","avatarUrl":"%s"}
                """.formatted(avatar), ALLOWED_ORIGIN);
        assertThat(setBoth.statusCode()).isEqualTo(200);
        JsonNode both = objectMapper.readTree(setBoth.body());
        assertThat(both.get("displayName").asString()).isEqualTo("New Name");
        assertThat(both.get("avatarUrl").asString()).isEqualTo(avatar);
        assertThat(both.get("email").asString()).isEqualTo(account.email());

        HttpResponse<String> onlyName = patch(account, """
                {"displayName":"Only Name"}
                """, ALLOWED_ORIGIN);
        assertThat(onlyName.statusCode()).isEqualTo(200);
        JsonNode nameOnly = objectMapper.readTree(onlyName.body());
        assertThat(nameOnly.get("displayName").asString()).isEqualTo("Only Name");
        assertThat(nameOnly.get("avatarUrl").asString()).isEqualTo(avatar);

        HttpResponse<String> clearAvatar = patch(account, """
                {"avatarUrl":null}
                """, ALLOWED_ORIGIN);
        assertThat(clearAvatar.statusCode()).isEqualTo(200);
        JsonNode cleared = objectMapper.readTree(clearAvatar.body());
        assertThat(cleared.get("displayName").asString()).isEqualTo("Only Name");
        assertThat(cleared.get("avatarUrl").isNull()).isTrue();

        HttpResponse<String> onlyAvatar = patch(account, """
                {"displayName":"Should Not Apply"}
                """, null);
        assertThat(onlyAvatar.statusCode()).isEqualTo(403);
        assertThat(onlyAvatar.body()).contains("\"code\":\"CSRF_ORIGIN_INVALID\"");
        assertThat(objectMapper.readTree(send(get("/api/v1/users/me", account.accessToken())).body())
                .get("displayName").asString()).isEqualTo("Only Name");

        assertThat(objectMapper.readTree(send(get("/api/v1/users/me", account.accessToken())).body())
                .get("avatarUrl").isNull()).isTrue();
    }

    @Test
    void patchValidatesEmptyMalformedAndImmutableFieldsWithoutStateChange() throws Exception {
        Account account = register("validation-" + UUID.randomUUID() + "@example.com");

        assertValidationField(patch(account, "{}", ALLOWED_ORIGIN), "request");
        assertValidationField(patch(account, """
                {"displayName":"a"}
                """, ALLOWED_ORIGIN), "displayName");
        assertValidationField(patch(account, """
                {"displayName":"   "}
                """, ALLOWED_ORIGIN), "displayName");
        assertValidationField(patch(account, """
                {"avatarUrl":"ftp://example.com/a.png"}
                """, ALLOWED_ORIGIN), "avatarUrl");

        for (String field : List.of("email", "id", "roles", "password")) {
            String value = field.equals("roles") ? "[\"ROLE_ADMIN\"]"
                    : field.equals("id") ? "\"" + UUID.randomUUID() + "\""
                    : "\"changed\"";
            HttpResponse<String> rejected = patch(account, """
                    {"%s":%s}
                    """.formatted(field, value), ALLOWED_ORIGIN);
            assertValidationField(rejected, field);
        }

        HttpResponse<String> noOrigin = patch(account, """
                {"displayName":"Valid Name"}
                """, null);
        assertThat(noOrigin.statusCode()).isEqualTo(403);
        assertThat(objectMapper.readTree(send(get("/api/v1/users/me", account.accessToken())).body())
                .get("displayName").asString()).isEqualTo("Profile User");
        assertThat(objectMapper.readTree(send(get("/api/v1/users/me", account.accessToken())).body())
                .get("email").asString()).isEqualTo(account.email());
    }

    @Test
    void wrongCurrentPasswordAndPolicyFailureDoNotRevokeSessions() throws Exception {
        Account account = register("wrong-" + UUID.randomUUID() + "@example.com");
        String originalHash = passwordHashOf(account.userId());

        HttpResponse<String> wrong = send(passwordChange(account.accessToken(), """
                {"currentPassword":"not the password","newPassword":"%s"}
                """.formatted(NEW_PASSWORD), ALLOWED_ORIGIN));
        assertValidationField(wrong, "currentPassword");
        assertThat(passwordHashOf(account.userId())).isEqualTo(originalHash);
        assertThat(activeFamilies(account.userId())).isEqualTo(1);

        HttpResponse<String> shortPassword = send(passwordChange(account.accessToken(), """
                {"currentPassword":"%s","newPassword":"short"}
                """.formatted(PASSWORD), ALLOWED_ORIGIN));
        assertValidationField(shortPassword, "newPassword");
        assertThat(activeFamilies(account.userId())).isEqualTo(1);

        HttpResponse<String> samePassword = send(passwordChange(account.accessToken(), """
                {"currentPassword":"%s","newPassword":"%s"}
                """.formatted(PASSWORD, PASSWORD), ALLOWED_ORIGIN));
        assertValidationField(samePassword, "newPassword");
        assertThat(passwordHashOf(account.userId())).isEqualTo(originalHash);
        assertThat(activeFamilies(account.userId())).isEqualTo(1);
        assertThat(refresh(account.refreshToken()).statusCode()).isEqualTo(200);
    }

    @Test
    void successfulPasswordChangeRevokesEveryFamilyForCallerAndKeepsAccessResidual() throws Exception {
        Account account = register("change-" + UUID.randomUUID() + "@example.com");
        HttpResponse<String> login = login(account.email(), PASSWORD);
        assertThat(login.statusCode()).isEqualTo(200);
        String secondAccessToken = objectMapper.readTree(login.body()).get("accessToken").asString();
        Account other = register("other-" + UUID.randomUUID() + "@example.com");
        assertThat(activeFamilies(account.userId())).isEqualTo(2);

        HttpResponse<String> noOrigin = send(passwordChange(account.accessToken(), """
                {"currentPassword":"%s","newPassword":"%s"}
                """.formatted(PASSWORD, NEW_PASSWORD), null));
        assertThat(noOrigin.statusCode()).isEqualTo(403);
        assertThat(activeFamilies(account.userId())).isEqualTo(2);

        HttpResponse<String> success = send(passwordChange(account.accessToken(), """
                {"currentPassword":"%s","newPassword":"%s"}
                """.formatted(PASSWORD, NEW_PASSWORD), ALLOWED_ORIGIN));
        assertThat(success.statusCode()).isEqualTo(204);
        assertThat(success.body()).isEmpty();
        assertThat(success.headers().firstValue("Cache-Control")).hasValueSatisfying(
                value -> assertThat(value).contains("no-store"));

        assertThat(activeFamilies(account.userId())).isZero();
        assertThat(activeFamilies(other.userId())).isEqualTo(1);
        assertThat(refresh(account.refreshToken()).statusCode()).isEqualTo(401);
        assertThat(refresh(other.refreshToken()).statusCode()).isEqualTo(200);

        String newHash = passwordHashOf(account.userId());
        assertThat(newHash).isNotEqualTo(PASSWORD);
        assertThat(newHash).startsWith("$2");
        assertThat(newHash).contains("$12$");

        HttpResponse<String> oldPasswordLogin = login(account.email(), PASSWORD);
        assertThat(oldPasswordLogin.statusCode()).isEqualTo(401);
        HttpResponse<String> newPasswordLogin = login(account.email(), NEW_PASSWORD);
        assertThat(newPasswordLogin.statusCode()).isEqualTo(200);

        HttpResponse<String> residualAccess = send(get("/api/v1/users/me", secondAccessToken));
        assertThat(residualAccess.statusCode()).isEqualTo(200);
        assertThat(residualAccess.body()).doesNotContain(NEW_PASSWORD).doesNotContain(newHash);
    }

    private Account register(String email) throws Exception {
        String body = """
                {"displayName":"Profile User","email":"%s","password":"%s"}
                """.formatted(email, PASSWORD);
        HttpResponse<String> response = client.send(HttpRequest.newBuilder()
                .uri(URI.create(base() + "/api/v1/auth/register"))
                .header("Origin", ALLOWED_ORIGIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode json = objectMapper.readTree(response.body());
        UUID userId = UUID.fromString(json.get("user").get("id").asString());
        String accessToken = json.get("accessToken").asString();
        String setCookie = response.headers().allValues("Set-Cookie").get(0);
        String refreshToken = setCookie.substring("recipehub_refresh=".length(), setCookie.indexOf(';'));
        return new Account(userId, email, accessToken, refreshToken);
    }

    private HttpRequest.Builder get(String path, String accessToken) {
        return HttpRequest.newBuilder()
                .uri(URI.create(base() + path))
                .header("Authorization", "Bearer " + accessToken)
                .GET();
    }

    private HttpResponse<String> patch(Account account, String body, String origin) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(base() + "/api/v1/users/me"))
                .header("Authorization", "Bearer " + account.accessToken())
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (origin != null) {
            builder.header("Origin", origin);
        }
        return send(builder);
    }

    private HttpRequest.Builder passwordChange(String accessToken, String body, String origin) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(base() + "/api/v1/users/me/password"))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (origin != null) {
            builder.header("Origin", origin);
        }
        return builder;
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        return send(HttpRequest.newBuilder()
                .uri(URI.create(base() + "/api/v1/auth/login"))
                .header("Origin", ALLOWED_ORIGIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                        StandardCharsets.UTF_8)));
    }

    private HttpResponse<String> refresh(String refreshToken) throws Exception {
        return send(HttpRequest.newBuilder()
                .uri(URI.create(base() + "/api/v1/auth/refresh"))
                .header("Origin", ALLOWED_ORIGIN)
                .header("X-CSRF-Header", "1")
                .header("Cookie", "recipehub_refresh=" + refreshToken)
                .POST(HttpRequest.BodyPublishers.noBody()));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String base() {
        return "http://127.0.0.1:" + port;
    }

    private String passwordHashOf(UUID userId) {
        return jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, userId);
    }

    private int activeFamilies(UUID userId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM refresh_token_families WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class, userId);
        return count == null ? 0 : count;
    }

    private void assertValidationField(HttpResponse<String> response, String field) {
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"code\":\"VALIDATION_FAILED\"")
                .contains("\"field\":\"" + field + "\"")
                .doesNotContain("Exception")
                .doesNotContain("at com.recipehub");
    }

    private record Account(UUID userId, String email, String accessToken, String refreshToken) {
    }
}
