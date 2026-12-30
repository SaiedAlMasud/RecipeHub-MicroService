package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@ExtendWith(OutputCaptureExtension.class)
@Tag("integration")
class LoginTests {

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

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearAuthData() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
    }

    @Test
    void loginReturns200AuthResponseNewFamilyAndUpdatesLastLoginAt(CapturedOutput output)
            throws Exception {
        UUID userId = register("Chef@Example.com", VALID_PASSWORD);
        assertThat(lastLoginAt(userId)).isNull();
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);

        HttpResponse<String> response = send(loginRequest(
                loginBody("  CHEF@example.com  ", VALID_PASSWORD),
                ALLOWED_ORIGIN,
                "application/json"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                value -> assertThat(value).contains("no-store"));

        JsonNode json = objectMapper.readTree(response.body());
        String accessToken = json.get("accessToken").asString();
        assertThat(accessToken).isNotBlank();
        assertThat(json.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(json.get("expiresIn").asLong()).isEqualTo(900);
        JsonNode user = json.get("user");
        assertThat(user.get("id").asString()).isEqualTo(userId.toString());
        assertThat(user.get("email").asString()).isEqualTo("chef@example.com");
        assertThat(user.get("displayName").asString()).isEqualTo("Test Cook");
        assertThat(user.get("roles")).hasSize(1);
        assertThat(user.get("roles").get(0).asString()).isEqualTo("ROLE_USER");
        assertThat(user.get("createdAt").asString()).isNotBlank();

        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ROLE_USER");

        Map<String, Object> storedUser = jdbc.queryForMap(
                "SELECT last_login_at, password_hash FROM users WHERE id = ?", userId);
        Instant lastLogin = ((Timestamp) storedUser.get("last_login_at")).toInstant();
        assertThat(lastLogin).isBetween(Instant.now().minusSeconds(5), Instant.now().plusSeconds(5));
        String passwordHash = (String) storedUser.get("password_hash");

        assertThat(count("refresh_token_families")).isEqualTo(2);
        assertThat(count("refresh_tokens")).isEqualTo(2);
        List<UUID> familyIds = jdbc.queryForList(
                "SELECT id FROM refresh_token_families ORDER BY created_at", UUID.class);
        assertThat(familyIds).doesNotHaveDuplicates();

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

        UUID newestFamilyId = jdbc.queryForObject(
                "SELECT id FROM refresh_token_families ORDER BY created_at DESC LIMIT 1", UUID.class);
        Map<String, Object> newestToken = jdbc.queryForMap(
                "SELECT family_id, token_hash, revoked_at FROM refresh_tokens WHERE family_id = ?",
                newestFamilyId);
        assertThat(newestToken.get("family_id")).isEqualTo(newestFamilyId);
        assertThat(newestToken.get("token_hash")).isEqualTo(sha256Hex(rawRefreshToken));
        assertThat(newestToken.get("revoked_at")).isNull();

        assertThat(response.body())
                .doesNotContain(rawRefreshToken)
                .doesNotContain(VALID_PASSWORD)
                .doesNotContain(passwordHash)
                .doesNotContain("passwordHash");
        assertThat(output.getAll())
                .doesNotContain(VALID_PASSWORD)
                .doesNotContain(rawRefreshToken)
                .doesNotContain(passwordHash);
    }

    @Test
    void unknownEmailWrongPasswordAndDisabledAccountBehaveIdentically() throws Exception {
        UUID enabledUserId = register("enabled-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD);
        String enabledEmail = emailOf(enabledUserId);
        String enabledHash = passwordHashOf(enabledUserId);

        UUID disabledUserId = register("disabled-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD);
        String disabledEmail = emailOf(disabledUserId);
        String disabledHash = passwordHashOf(disabledUserId);
        jdbc.update("UPDATE users SET enabled = false WHERE id = ?", disabledUserId);

        int familiesBefore = count("refresh_token_families");
        int tokensBefore = count("refresh_tokens");

        HttpResponse<String> unknown = send(loginRequest(
                loginBody("unknown-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD),
                ALLOWED_ORIGIN, "application/json"));
        HttpResponse<String> wrongPassword = send(loginRequest(
                loginBody(enabledEmail, "wrong password value"),
                ALLOWED_ORIGIN, "application/json"));
        HttpResponse<String> disabled = send(loginRequest(
                loginBody(disabledEmail, VALID_PASSWORD),
                ALLOWED_ORIGIN, "application/json"));

        for (HttpResponse<String> response : List.of(unknown, wrongPassword, disabled)) {
            assertEnvelope(response, 401, "INVALID_CREDENTIALS");
            assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
            assertThat(response.headers().firstValue("WWW-Authenticate")).isEmpty();
            JsonNode json = objectMapper.readTree(response.body());
            assertThat(json.get("message").asString()).isEqualTo("Invalid email or password");
            assertThat(json.has("details")).isFalse();
            assertThat(json.size()).isEqualTo(6);
            assertThat(json.has("timestamp")).isTrue();
            assertThat(json.has("path")).isTrue();
            assertThat(json.has("requestId")).isTrue();
            assertThat(response.body())
                    .doesNotContain(VALID_PASSWORD)
                    .doesNotContain("wrong password value")
                    .doesNotContain(enabledHash)
                    .doesNotContain(disabledHash);
        }

        assertThat(lastLoginAt(enabledUserId)).isNull();
        assertThat(lastLoginAt(disabledUserId)).isNull();
        assertThat(passwordHashOf(enabledUserId)).isEqualTo(enabledHash);
        assertThat(passwordHashOf(disabledUserId)).isEqualTo(disabledHash);
        assertThat(count("refresh_token_families")).isEqualTo(familiesBefore);
        assertThat(count("refresh_tokens")).isEqualTo(tokensBefore);
    }

    @Test
    void unknownEmailVerifiesAgainstDummyBcrypt12Hash() throws Exception {
        UUID userId = register("dummy-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD);
        String storedHash = passwordHashOf(userId);
        clearInvocations(passwordEncoder);

        String attemptedPassword = "unknown account password";
        HttpResponse<String> response = send(loginRequest(
                loginBody("missing-" + UUID.randomUUID() + "@example.com", attemptedPassword),
                ALLOWED_ORIGIN, "application/json"));
        assertEnvelope(response, 401, "INVALID_CREDENTIALS");

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder, times(1)).matches(eq(attemptedPassword), hashCaptor.capture());
        String verifiedHash = hashCaptor.getValue();
        assertThat(verifiedHash).isNotEqualTo(storedHash);
        assertThat(verifiedHash).startsWith("$2");
        assertThat(verifiedHash).contains("$12$");
    }

    @Test
    void lastLoginAtIsUpdatedOnlyOnSuccess() throws Exception {
        UUID userId = register("last-login-" + UUID.randomUUID() + "@example.com", VALID_PASSWORD);
        String email = emailOf(userId);
        Instant previousLogin = Instant.parse("2026-01-02T03:04:05Z");
        jdbc.update("UPDATE users SET last_login_at = ? WHERE id = ?",
                Timestamp.from(previousLogin), userId);

        HttpResponse<String> wrongPassword = send(loginRequest(
                loginBody(email, "wrong password value"), ALLOWED_ORIGIN, "application/json"));
        assertEnvelope(wrongPassword, 401, "INVALID_CREDENTIALS");
        assertThat(lastLoginAt(userId)).isEqualTo(previousLogin);

        HttpResponse<String> success = send(loginRequest(
                loginBody(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertThat(success.statusCode()).isEqualTo(200);
        Instant updatedLogin = lastLoginAt(userId);
        assertThat(updatedLogin).isAfter(previousLogin);
        assertThat(updatedLogin).isBetween(Instant.now().minusSeconds(5), Instant.now().plusSeconds(5));
    }

    @Test
    void separateLoginCreatesSeparateFamily() throws Exception {
        String email = "families-" + UUID.randomUUID() + "@example.com";
        register(email, VALID_PASSWORD);

        HttpResponse<String> firstLogin = send(loginRequest(
                loginBody(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertThat(firstLogin.statusCode()).isEqualTo(200);
        HttpResponse<String> secondLogin = send(loginRequest(
                loginBody(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertThat(secondLogin.statusCode()).isEqualTo(200);

        String firstCookie = refreshCookieValue(firstLogin);
        String secondCookie = refreshCookieValue(secondLogin);
        assertThat(firstCookie).isNotBlank().isNotEqualTo(secondCookie);

        assertThat(count("refresh_token_families")).isEqualTo(3);
        assertThat(count("refresh_tokens")).isEqualTo(3);
        List<UUID> familyIds = jdbc.queryForList(
                "SELECT id FROM refresh_token_families", UUID.class);
        assertThat(familyIds).doesNotHaveDuplicates();
        List<UUID> tokenFamilies = jdbc.queryForList(
                "SELECT family_id FROM refresh_tokens", UUID.class);
        assertThat(tokenFamilies).containsExactlyInAnyOrderElementsOf(familyIds);
        assertThat(jdbc.queryForList("SELECT token_hash FROM refresh_tokens", String.class))
                .contains(sha256Hex(firstCookie), sha256Hex(secondCookie))
                .doesNotContain(firstCookie, secondCookie);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM refresh_tokens WHERE revoked_at IS NOT NULL", Integer.class))
                .isZero();
    }

    @Test
    void passwordHashUpgradeOccursOnlyAfterSuccessfulVerification(CapturedOutput output)
            throws Exception {
        String email = "upgrade-" + UUID.randomUUID() + "@example.com";
        UUID userId = register(email, VALID_PASSWORD);
        String strength10Hash = new BCryptPasswordEncoder(10).encode(VALID_PASSWORD);
        jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", strength10Hash, userId);

        HttpResponse<String> failed = send(loginRequest(
                loginBody(email, "wrong password value"), ALLOWED_ORIGIN, "application/json"));
        assertEnvelope(failed, 401, "INVALID_CREDENTIALS");
        assertThat(passwordHashOf(userId)).isEqualTo(strength10Hash);
        assertThat(lastLoginAt(userId)).isNull();

        jdbc.update("UPDATE users SET enabled = false WHERE id = ?", userId);
        HttpResponse<String> disabled = send(loginRequest(
                loginBody(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertEnvelope(disabled, 401, "INVALID_CREDENTIALS");
        assertThat(passwordHashOf(userId)).isEqualTo(strength10Hash);
        assertThat(lastLoginAt(userId)).isNull();

        jdbc.update("UPDATE users SET enabled = true WHERE id = ?", userId);
        HttpResponse<String> success = send(loginRequest(
                loginBody(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertThat(success.statusCode()).isEqualTo(200);
        String upgradedHash = passwordHashOf(userId);
        assertThat(upgradedHash).isNotEqualTo(strength10Hash);
        assertThat(upgradedHash).contains("$12$");
        assertThat(new BCryptPasswordEncoder().matches(VALID_PASSWORD, upgradedHash)).isTrue();
        assertThat(success.body()).doesNotContain(upgradedHash).doesNotContain(VALID_PASSWORD);
        assertThat(output.getAll()).doesNotContain(upgradedHash).doesNotContain(VALID_PASSWORD);
    }

    @Test
    void loginRequiresExactAllowedOriginAndJsonContentType() throws Exception {
        String email = "guards-" + UUID.randomUUID() + "@example.com";
        UUID userId = register(email, VALID_PASSWORD);
        String body = loginBody(email, VALID_PASSWORD);

        for (String origin : new String[] {null, "", "null", "http://evil.example",
                "https://localhost:5173", "http://localhost:5173/"}) {
            HttpResponse<String> response = send(loginRequest(body, origin, "application/json"));
            assertEnvelope(response, 403, "CSRF_ORIGIN_INVALID");
            assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        }

        HttpResponse<String> textPlain = send(loginRequest(body, ALLOWED_ORIGIN, "text/plain"));
        assertEnvelope(textPlain, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertThat(textPlain.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> missingContentType = send(loginRequest(body, ALLOWED_ORIGIN, null));
        assertEnvelope(missingContentType, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertThat(missingContentType.headers().firstValue("Set-Cookie")).isEmpty();

        assertThat(lastLoginAt(userId)).isNull();
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void loginValidatesRequestShapeWithoutStateChanges() throws Exception {
        String email = "validation-" + UUID.randomUUID() + "@example.com";
        UUID userId = register(email, VALID_PASSWORD);
        String passwordHash = passwordHashOf(userId);

        HttpResponse<String> missingEmail = send(loginRequest("""
                {"password":"%s"}
                """.formatted(VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(missingEmail, "email");

        HttpResponse<String> invalidEmail = send(loginRequest("""
                {"email":"not-an-email","password":"%s"}
                """.formatted(VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(invalidEmail, "email");

        HttpResponse<String> missingPassword = send(loginRequest("""
                {"email":"%s"}
                """.formatted(email), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(missingPassword, "password");

        HttpResponse<String> blankPassword = send(loginRequest("""
                {"email":"%s","password":"   "}
                """.formatted(email), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(blankPassword, "password");

        HttpResponse<String> unknownField = send(loginRequest("""
                {"email":"%s","password":"%s","rememberMe":true}
                """.formatted(email, VALID_PASSWORD), ALLOWED_ORIGIN, "application/json"));
        assertValidationField(unknownField, "rememberMe");

        HttpResponse<String> shortPasswordNotRejectedAsValidation = send(loginRequest(
                loginBody(email, "short"), ALLOWED_ORIGIN, "application/json"));
        assertEnvelope(shortPasswordNotRejectedAsValidation, 401, "INVALID_CREDENTIALS");

        assertThat(lastLoginAt(userId)).isNull();
        assertThat(passwordHashOf(userId)).isEqualTo(passwordHash);
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    private UUID register(String email, String password) throws Exception {
        String body = """
                {
                  "displayName": "Test Cook",
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);
        HttpResponse<String> response = send(HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/register"))
                .header("Origin", ALLOWED_ORIGIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)));
        assertThat(response.statusCode()).isEqualTo(201);
        return UUID.fromString(objectMapper.readTree(response.body())
                .get("user").get("id").asString());
    }

    private String loginBody(String email, String password) {
        return """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);
    }

    private HttpRequest.Builder loginRequest(String body, String origin, String contentType) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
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

    private String emailOf(UUID userId) {
        return jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, userId);
    }

    private String passwordHashOf(UUID userId) {
        return jdbc.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?", String.class, userId);
    }

    private Instant lastLoginAt(UUID userId) {
        Timestamp timestamp = jdbc.queryForObject(
                "SELECT last_login_at FROM users WHERE id = ?", Timestamp.class, userId);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String refreshCookieValue(HttpResponse<String> response) {
        String setCookie = response.headers().allValues("Set-Cookie").get(0);
        return setCookie.substring("recipehub_refresh=".length(), setCookie.indexOf(';'));
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    private String sha256Hex(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertValidationField(HttpResponse<String> response, String field) {
        assertEnvelope(response, 400, "VALIDATION_FAILED");
        assertThat(response.body()).contains("\"field\":\"" + field + "\"");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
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
