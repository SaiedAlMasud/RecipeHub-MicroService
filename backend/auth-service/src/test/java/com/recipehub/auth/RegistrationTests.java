package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@ExtendWith(OutputCaptureExtension.class)
@Tag("integration")
class RegistrationTests {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String VALID_PASSWORD = "correct horse battery";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void clearAuthData() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
    }

    @Test
    void registrationReturns201AuthResponseAndSetsSecureRefreshCookie(CapturedOutput output)
            throws Exception {
        String body = """
                {
                  "displayName": "  Nusrat J.  ",
                  "email": "  Nusrat@Example.COM  ",
                  "password": "%s",
                  "avatarUrl": " https://example.com/avatar.jpg "
                }
                """.formatted(VALID_PASSWORD);

        HttpResponse<String> response = send(registerRequest(body, ALLOWED_ORIGIN, "application/json"));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                value -> assertThat(value).contains("no-store"));

        JsonNode json = objectMapper.readTree(response.body());
        String accessToken = json.get("accessToken").asString();
        JsonNode user = json.get("user");
        UUID userId = UUID.fromString(user.get("id").asString());
        assertThat(accessToken).isNotBlank();
        assertThat(json.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(json.get("expiresIn").asLong()).isEqualTo(900);
        assertThat(user.get("email").asString()).isEqualTo("nusrat@example.com");
        assertThat(user.get("displayName").asString()).isEqualTo("Nusrat J.");
        assertThat(user.get("avatarUrl").asString()).isEqualTo("https://example.com/avatar.jpg");
        assertThat(user.get("roles")).hasSize(1);
        assertThat(user.get("roles").get(0).asString()).isEqualTo("ROLE_USER");
        assertThat(user.get("createdAt").asString()).isNotBlank();

        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ROLE_USER");

        Map<String, Object> storedUser = jdbc.queryForMap("""
                SELECT id, email, password_hash, display_name, avatar_url, enabled
                FROM users
                """);
        assertThat(storedUser.get("id")).isEqualTo(userId);
        assertThat(storedUser.get("email")).isEqualTo("nusrat@example.com");
        assertThat(storedUser.get("display_name")).isEqualTo("Nusrat J.");
        assertThat(storedUser.get("avatar_url")).isEqualTo("https://example.com/avatar.jpg");
        assertThat(storedUser.get("enabled")).isEqualTo(true);
        String passwordHash = (String) storedUser.get("password_hash");
        assertThat(passwordHash).startsWith("$2");
        assertThat(passwordHash).contains("$12$");
        assertThat(new BCryptPasswordEncoder().matches(VALID_PASSWORD, passwordHash)).isTrue();

        assertThat(count("users")).isEqualTo(1);
        assertThat(count("user_roles")).isEqualTo(1);
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT role FROM user_roles", String.class))
                .containsExactly("ROLE_USER");

        List<String> setCookies = response.headers().allValues("Set-Cookie");
        assertThat(setCookies).hasSize(1);
        String setCookie = setCookies.get(0);
        assertThat(setCookie).startsWith("recipehub_refresh=");
        assertThat(setCookie).contains("Path=/api/v1/auth");
        assertThat(setCookie).contains("HttpOnly");
        assertThat(setCookie).contains("Secure");
        assertThat(setCookie).contains("SameSite=Strict");
        assertThat(setCookie).contains("Max-Age=604800");
        assertThat(setCookie).doesNotContain("Domain=");
        String rawRefreshToken = setCookie.substring(
                "recipehub_refresh=".length(),
                setCookie.indexOf(';'));

        assertThat(rawRefreshToken).isNotBlank();
        assertThat(response.body()).doesNotContain(rawRefreshToken);
        assertThat(response.body()).doesNotContain(VALID_PASSWORD);
        assertThat(response.body()).doesNotContain(passwordHash);
        assertThat(response.body()).doesNotContain("passwordHash");

        Map<String, Object> family = jdbc.queryForMap("""
                SELECT user_id, created_at, expires_at, revoked_at
                FROM refresh_token_families
                """);
        assertThat(family.get("user_id")).isEqualTo(userId);
        assertThat(family.get("revoked_at")).isNull();
        Instant familyCreated = ((java.sql.Timestamp) family.get("created_at")).toInstant();
        Instant familyExpires = ((java.sql.Timestamp) family.get("expires_at")).toInstant();
        assertThat(Duration.between(familyCreated, familyExpires).toSeconds())
                .isBetween(Duration.ofDays(30).toSeconds() - 5, Duration.ofDays(30).toSeconds());

        Map<String, Object> refreshToken = jdbc.queryForMap("""
                SELECT token_hash, created_at, expires_at, revoked_at, replaced_by_id
                FROM refresh_tokens
                """);
        String storedHash = (String) refreshToken.get("token_hash");
        assertThat(storedHash).isEqualTo(sha256Hex(rawRefreshToken));
        assertThat(storedHash).isNotEqualTo(rawRefreshToken);
        assertThat(storedHash).matches("^[0-9a-f]{64}$");
        assertThat(refreshToken.get("revoked_at")).isNull();
        assertThat(refreshToken.get("replaced_by_id")).isNull();
        Instant tokenCreated = ((java.sql.Timestamp) refreshToken.get("created_at")).toInstant();
        Instant tokenExpires = ((java.sql.Timestamp) refreshToken.get("expires_at")).toInstant();
        assertThat(Duration.between(tokenCreated, tokenExpires).toSeconds())
                .isBetween(Duration.ofDays(7).toSeconds() - 5, Duration.ofDays(7).toSeconds());

        assertThat(output.getAll())
                .doesNotContain(VALID_PASSWORD)
                .doesNotContain(rawRefreshToken)
                .doesNotContain(storedHash);
    }

    @Test
    void registrationRequiresExactAllowedOrigin() throws Exception {
        String body = registerBody("origin-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD);

        HttpResponse<String> missing = send(registerRequest(body, null, "application/json"));
        assertEnvelope(missing, 403, "CSRF_ORIGIN_INVALID");
        assertThat(missing.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(count("users")).isZero();

        HttpResponse<String> disallowed = send(registerRequest(
                body, "http://evil.example", "application/json"));
        assertEnvelope(disallowed, 403, "CSRF_ORIGIN_INVALID");
        assertThat(disallowed.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(count("users")).isZero();
        assertThat(count("user_roles")).isZero();
        assertThat(count("refresh_token_families")).isZero();
        assertThat(count("refresh_tokens")).isZero();
    }

    @Test
    void registrationRequiresJsonContentType() throws Exception {
        String body = registerBody("json-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD);

        HttpResponse<String> textPlain = send(registerRequest(body, ALLOWED_ORIGIN, "text/plain"));
        assertEnvelope(textPlain, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertThat(textPlain.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> missingContentType = send(registerRequest(body, ALLOWED_ORIGIN, null));
        assertEnvelope(missingContentType, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertThat(missingContentType.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(count("users")).isZero();
    }

    @Test
    void registrationRejectsUnknownFields() throws Exception {
        String email = "unknown-" + UUID.randomUUID() + "@example.com";
        String body = """
                {
                  "displayName": "Unknown Field",
                  "email": "%s",
                  "password": "%s",
                  "roles": ["ROLE_ADMIN"]
                }
                """.formatted(email, VALID_PASSWORD);

        HttpResponse<String> response = send(registerRequest(body, ALLOWED_ORIGIN, "application/json"));

        assertEnvelope(response, 400, "VALIDATION_FAILED");
        assertThat(response.body()).contains("\"field\":\"roles\"");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(count("users")).isZero();
    }

    @Test
    void duplicateEmailReturns409WithCanonicalEnvelopeAndLeavesNoPartialData() throws Exception {
        String firstEmail = "Chef-" + UUID.randomUUID() + "@Example.COM";
        HttpResponse<String> first = send(registerRequest(
                registerBody(firstEmail, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(count("users")).isEqualTo(1);
        assertThat(count("user_roles")).isEqualTo(1);
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);

        String duplicateEmail = "  " + firstEmail.toUpperCase() + "  ";
        HttpResponse<String> duplicate = send(registerRequest(
                registerBody(duplicateEmail, "another good password"),
                ALLOWED_ORIGIN,
                "application/json"));

        assertEnvelope(duplicate, 409, "EMAIL_ALREADY_EXISTS");
        assertThat(duplicate.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(duplicate.body())
                .doesNotContain("another good password")
                .doesNotContain("$2");
        assertThat(count("users")).isEqualTo(1);
        assertThat(count("user_roles")).isEqualTo(1);
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void concurrentDuplicateEmailRegistrationReturnsOne201AndOne409Never500() throws Exception {
        String email = "race-" + UUID.randomUUID() + "@example.com";
        String firstBody = registerBody(email, VALID_PASSWORD);
        String secondBody = """
                {
                  "displayName": "Second Racer",
                  "email": "%s",
                  "password": "another good password"
                }
                """.formatted(email.toUpperCase());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<HttpResponse<String>> first = executor.submit(() -> {
                start.await();
                return send(registerRequest(firstBody, ALLOWED_ORIGIN, "application/json"));
            });
            Future<HttpResponse<String>> second = executor.submit(() -> {
                start.await();
                return send(registerRequest(secondBody, ALLOWED_ORIGIN, "application/json"));
            });
            start.countDown();

            HttpResponse<String> responseOne = first.get();
            HttpResponse<String> responseTwo = second.get();
            List<Integer> statuses = List.of(
                    responseOne.statusCode(), responseTwo.statusCode());
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
            HttpResponse<String> conflict = responseOne.statusCode() == 409 ? responseOne : responseTwo;
            HttpResponse<String> created = responseOne.statusCode() == 201 ? responseOne : responseTwo;
            assertEnvelope(conflict, 409, "EMAIL_ALREADY_EXISTS");
            assertThat(created.headers().firstValue("Set-Cookie")).isPresent();
            assertThat(conflict.headers().firstValue("Set-Cookie")).isEmpty();
        } finally {
            executor.shutdownNow();
        }

        assertThat(count("users")).isEqualTo(1);
        assertThat(count("user_roles")).isEqualTo(1);
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void passwordPolicyEnforcesUtf8ByteLimits() throws Exception {
        assertPasswordRejected("short7");
        assertPasswordRejected("a".repeat(73));
        assertPasswordRejected("é".repeat(37));
        assertPasswordRejected("        ");

        assertPasswordAccepted("12345678");
        assertPasswordAccepted("a".repeat(72));
        assertPasswordAccepted("é".repeat(36));
    }

    @Test
    void invalidProfileFieldsAreRejectedWithValidationDetails() throws Exception {
        String email = "validation-" + UUID.randomUUID() + "@example.com";

        HttpResponse<String> shortName = send(registerRequest("""
                {"displayName":" A ","email":"%s","password":"%s"}
                """.formatted(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(shortName, "displayName");

        HttpResponse<String> invalidEmail = send(registerRequest("""
                {"displayName":"Valid Name","email":"not-an-email","password":"%s"}
                """.formatted(VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(invalidEmail, "email");

        for (String avatarUrl : List.of("ftp://example.com/a.png", "/relative/avatar.png", "")) {
            HttpResponse<String> invalidAvatar = send(registerRequest("""
                    {"displayName":"Valid Name","email":"%s","password":"%s","avatarUrl":"%s"}
                    """.formatted("avatar-" + UUID.randomUUID() + "@example.com",
                    VALID_PASSWORD, avatarUrl), ALLOWED_ORIGIN, "application/json"));
            assertValidationField(invalidAvatar, "avatarUrl");
        }
        assertThat(count("users")).isZero();
    }

    private void assertPasswordRejected(String password) throws Exception {
        String email = "password-reject-" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> response = send(registerRequest(
                registerBody(email, password), ALLOWED_ORIGIN, "application/json"));
        assertEnvelope(response, 400, "VALIDATION_FAILED");
        assertThat(response.body()).contains("\"field\":\"password\"");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = ?", Integer.class, email)).isZero();
    }

    private void assertPasswordAccepted(String password) throws Exception {
        String email = "password-accept-" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> response = send(registerRequest(
                registerBody(email, password), ALLOWED_ORIGIN, "application/json"));
        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.headers().firstValue("Set-Cookie")).isPresent();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = ?", Integer.class, email)).isEqualTo(1);
    }

    private void assertValidationField(HttpResponse<String> response, String field) {
        assertEnvelope(response, 400, "VALIDATION_FAILED");
        assertThat(response.body()).contains("\"field\":\"" + field + "\"");
    }

    private String registerBody(String email, String password) {
        return """
                {
                  "displayName": "Test Cook",
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);
    }

    private HttpRequest.Builder registerRequest(String body, String origin, String contentType) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/register"))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (origin != null) {
            builder.header("Origin", origin);
        }
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        return builder;
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    private String sha256Hex(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertEnvelope(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                value -> assertThat(value).contains("no-store"));
        assertThat(response.body())
                .contains("\"status\":" + status)
                .contains("\"code\":\"" + code + "\"")
                .contains("\"requestId\":")
                .doesNotContain("Exception")
                .doesNotContain("at com.recipehub")
                .doesNotContain("stackTrace");
    }
}
