package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javax.sql.DataSource;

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
class LogoutTests {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String VALID_PASSWORD = "correct horse battery";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void clearAuthData() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
    }

    @Test
    void missingInvalidAndExpiredLogoutCookiesAreIdempotentAndClearCookie() throws Exception {
        HttpResponse<String> missing = logoutRequest(null, ALLOWED_ORIGIN, "1");
        assertThat(missing.statusCode()).isEqualTo(204);
        assertClearingCookie(missing);
        assertThat(count("refresh_token_families")).isZero();

        HttpResponse<String> malformed = logoutRequest("not-a-token", ALLOWED_ORIGIN, "1");
        assertThat(malformed.statusCode()).isEqualTo(204);
        assertClearingCookie(malformed);
        assertThat(count("refresh_token_families")).isZero();

        Registration registration = register();
        jdbc.update("""
                UPDATE refresh_tokens
                SET created_at = ?, expires_at = ?
                WHERE token_hash = ?
                """,
                Timestamp.from(Instant.now().minus(Duration.ofDays(8))),
                Timestamp.from(Instant.now().minus(Duration.ofHours(1))),
                sha256Hex(registration.refreshCookie()));
        Instant familyExpiresBefore = familyExpires(registration.familyId());

        HttpResponse<String> expired = logoutRequest(
                registration.refreshCookie(), ALLOWED_ORIGIN, "1");

        assertThat(expired.statusCode()).isEqualTo(204);
        assertClearingCookie(expired);
        assertThat(tokenByHash(sha256Hex(registration.refreshCookie())).get("revoked_at"))
                .isNull();
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(familyExpires(registration.familyId())).isEqualTo(familyExpiresBefore);
    }

    @Test
    void currentLogoutRevokesOnlyPresentedTokenLeavesFamilyAndIsRepeatable() throws Exception {
        Registration registration = register();
        Instant familyExpiresBefore = familyExpires(registration.familyId());

        HttpResponse<String> first = logoutRequest(
                registration.refreshCookie(), ALLOWED_ORIGIN, "1");

        assertThat(first.statusCode()).isEqualTo(204);
        assertThat(first.body()).isEmpty();
        assertClearingCookie(first);
        Map<String, Object> token = tokenByHash(sha256Hex(registration.refreshCookie()));
        Instant revokedAt = instant(token.get("revoked_at"));
        assertThat(revokedAt).isNotNull();
        assertThat(token.get("replaced_by_id")).isNull();
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(familyExpires(registration.familyId())).isEqualTo(familyExpiresBefore);
        assertThat(count("refresh_tokens")).isEqualTo(1);

        HttpResponse<String> repeated = logoutRequest(
                registration.refreshCookie(), ALLOWED_ORIGIN, "1");

        assertThat(repeated.statusCode()).isEqualTo(204);
        assertClearingCookie(repeated);
        assertThat(instant(tokenByHash(sha256Hex(registration.refreshCookie()))
                .get("revoked_at"))).isEqualTo(revokedAt);
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void logoutWithPredecessorNeverRevokesFamilyOrCurrentSuccessor() throws Exception {
        Registration registration = register();
        HttpResponse<String> rotated = refresh(registration.refreshCookie());
        assertThat(rotated.statusCode()).isEqualTo(200);
        String successorCookie = cookieValue(
                rotated.headers().allValues("Set-Cookie").get(0));

        HttpResponse<String> oldLogout = logoutRequest(
                registration.refreshCookie(), ALLOWED_ORIGIN, "1");

        assertThat(oldLogout.statusCode()).isEqualTo(204);
        assertClearingCookie(oldLogout);
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        Map<String, Object> predecessor = tokenByHash(
                sha256Hex(registration.refreshCookie()));
        Map<String, Object> successor = tokenByHash(sha256Hex(successorCookie));
        assertThat(predecessor.get("replaced_by_id")).isEqualTo(successor.get("id"));
        assertThat(successor.get("revoked_at")).isNull();
        assertThat(count("refresh_tokens")).isEqualTo(2);

        HttpResponse<String> successorStillWorks = refresh(successorCookie);
        assertThat(successorStillWorks.statusCode()).isEqualTo(200);
    }

    @Test
    void csrfAndOriginFailuresOnLogoutChangeNothingAndClearNoCookie() throws Exception {
        Registration registration = register();
        String hash = sha256Hex(registration.refreshCookie());

        for (HttpResponse<String> rejected : List.of(
                logoutRequest(registration.refreshCookie(), ALLOWED_ORIGIN, null),
                logoutRequest(registration.refreshCookie(), ALLOWED_ORIGIN, "0"),
                logoutRequest(registration.refreshCookie(), null, "1"),
                logoutRequest(registration.refreshCookie(), "http://evil.example", "1"))) {
            assertThat(rejected.statusCode()).isEqualTo(403);
            assertThat(rejected.headers().allValues("Set-Cookie")).isEmpty();
            assertThat(rejected.body())
                    .contains("CSRF_")
                    .doesNotContain(registration.refreshCookie());
        }

        assertThat(tokenByHash(hash).get("revoked_at")).isNull();
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(count("refresh_tokens")).isEqualTo(1);

        HttpResponse<String> valid = logoutRequest(
                registration.refreshCookie(), ALLOWED_ORIGIN, "1");
        assertThat(valid.statusCode()).isEqualTo(204);
        assertThat(tokenByHash(hash).get("revoked_at")).isNotNull();
    }

    @Test
    void logoutAllRequiresBearerAndOriginAndCsrfOnlyWhenCookieIsSent() throws Exception {
        Registration first = register();
        Registration second = register();
        Instant firstRevokedBefore = familyRevokedAt(first.familyId());

        HttpResponse<String> noBearer = send(request("/api/v1/auth/logout-all")
                .header("Origin", ALLOWED_ORIGIN)
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(noBearer.statusCode()).isEqualTo(401);
        assertThat(noBearer.body()).contains("\"code\":\"AUTHENTICATION_REQUIRED\"");

        HttpResponse<String> missingOrigin = send(request("/api/v1/auth/logout-all")
                .header("Authorization", bearer(first.accessToken()))
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(missingOrigin.statusCode()).isEqualTo(403);
        assertThat(missingOrigin.body()).contains("\"code\":\"CSRF_ORIGIN_INVALID\"");
        assertThat(familyRevokedAt(first.familyId())).isEqualTo(firstRevokedBefore);
        assertThat(familyRevokedAt(second.familyId())).isNull();

        HttpResponse<String> cookieWithoutCsrf = send(request("/api/v1/auth/logout-all")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(first.accessToken()))
                .header("Cookie", "recipehub_refresh=" + second.refreshCookie())
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(cookieWithoutCsrf.statusCode()).isEqualTo(403);
        assertThat(cookieWithoutCsrf.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(cookieWithoutCsrf.body()).contains("\"code\":\"CSRF_HEADER_MISSING\"");
        assertThat(familyRevokedAt(first.familyId())).isEqualTo(firstRevokedBefore);
        assertThat(familyRevokedAt(second.familyId())).isNull();

        HttpResponse<String> bearerOnly = send(request("/api/v1/auth/logout-all")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(first.accessToken()))
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(bearerOnly.statusCode()).isEqualTo(204);
        assertThat(bearerOnly.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(familyRevokedAt(first.familyId())).isNotNull();
        assertThat(familyRevokedAt(second.familyId())).isNull();
    }

    @Test
    void logoutAllUsesOnlyJwtSubjectAndRevokesEveryFamilyForThatUser() throws Exception {
        Registration user = register();
        String email = user.email();
        HttpResponse<String> login = login(email, VALID_PASSWORD);
        assertThat(login.statusCode()).isEqualTo(200);
        String secondCookie = cookieValue(login.headers().allValues("Set-Cookie").get(0));
        String secondAccessToken = objectMapper.readTree(login.body())
                .get("accessToken").asString();
        Registration other = register();
        assertThat(count("refresh_token_families")).isEqualTo(3);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM refresh_token_families WHERE user_id = ?",
                Integer.class, user.userId())).isEqualTo(2);

        HttpResponse<String> response = send(request("/api/v1/auth/logout-all")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(user.accessToken()))
                .header("Cookie", "recipehub_refresh=" + other.refreshCookie())
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody()));

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM refresh_token_families
                WHERE user_id = ? AND revoked_at IS NULL
                """, Integer.class, user.userId())).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM refresh_token_families
                WHERE user_id = ? AND revoked_at IS NOT NULL
                """, Integer.class, user.userId())).isEqualTo(2);
        assertThat(familyRevokedAt(other.familyId())).isNull();
        assertThat(refresh(user.refreshCookie()).statusCode()).isEqualTo(401);
        assertThat(refresh(secondCookie).statusCode()).isEqualTo(401);

        HttpResponse<String> protectedWithResidualAccessToken = send(
                request("/test/security/protected")
                        .header("Authorization", bearer(secondAccessToken))
                        .GET());
        assertThat(protectedWithResidualAccessToken.statusCode()).isEqualTo(200);
        assertThat(protectedWithResidualAccessToken.body())
                .contains(user.userId().toString());
    }

    @Test
    void concurrentLogoutAndRefreshWithRealThreadsLeavesNoLiveRefreshToken() throws Exception {
        Registration registration = register();
        String tokenHash = sha256Hex(registration.refreshCookie());
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (Connection blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            try (PreparedStatement statement = blocker.prepareStatement(
                    "SELECT id FROM refresh_tokens WHERE token_hash = ? FOR UPDATE")) {
                statement.setString(1, tokenHash);
                statement.executeQuery().close();
            }
            int baseline = ungrantedLocks();
            Future<HttpResponse<String>> logout = executor.submit(
                    () -> logoutRequest(registration.refreshCookie(), ALLOWED_ORIGIN, "1"));
            awaitCondition("logout waiting on token row",
                    () -> ungrantedLocks() >= baseline + 1);

            Future<HttpResponse<String>> refresh = executor.submit(
                    () -> refresh(registration.refreshCookie()));
            awaitCondition("refresh waiting on family row",
                    () -> ungrantedLocks() >= baseline + 2);

            blocker.rollback();

            HttpResponse<String> logoutResponse = logout.get(20, TimeUnit.SECONDS);
            HttpResponse<String> refreshResponse = refresh.get(20, TimeUnit.SECONDS);

            assertThat(logoutResponse.statusCode()).isEqualTo(204);
            assertClearingCookie(logoutResponse);
            assertThat(refreshResponse.statusCode()).isEqualTo(401);
            assertThat(refreshResponse.body()).contains("\"code\":\"REFRESH_TOKEN_REUSED\"");
            assertThat(familyRevokedAt(registration.familyId())).isNotNull();
            assertThat(count("refresh_tokens")).isEqualTo(1);
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM refresh_tokens WHERE revoked_at IS NULL",
                    Integer.class)).isZero();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentLogoutAllAndRefreshWithRealThreadsLeavesNoActiveFamily() throws Exception {
        Registration registration = register();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (Connection blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            try (PreparedStatement statement = blocker.prepareStatement(
                    "SELECT id FROM refresh_token_families WHERE id = ? FOR UPDATE")) {
                statement.setObject(1, registration.familyId());
                statement.executeQuery().close();
            }
            int baseline = ungrantedLocks();
            Future<HttpResponse<String>> logoutAll = executor.submit(
                    () -> logoutAllRequest(registration.accessToken()));
            awaitCondition("logout-all waiting on family row",
                    () -> ungrantedLocks() >= baseline + 1);

            Future<HttpResponse<String>> refresh = executor.submit(
                    () -> refresh(registration.refreshCookie()));
            awaitCondition("refresh waiting on family row",
                    () -> ungrantedLocks() >= baseline + 2);

            blocker.rollback();

            HttpResponse<String> logoutAllResponse = logoutAll.get(20, TimeUnit.SECONDS);
            HttpResponse<String> refreshResponse = refresh.get(20, TimeUnit.SECONDS);

            assertThat(logoutAllResponse.statusCode()).isEqualTo(204);
            assertThat(familyRevokedAt(registration.familyId())).isNotNull();
            assertThat(refreshResponse.statusCode()).isEqualTo(401);
            assertThat(refreshResponse.body()).contains("\"code\":\"REFRESH_TOKEN_REUSED\"");
            assertThat(jdbc.queryForObject("""
                    SELECT count(*)
                    FROM refresh_tokens t
                    JOIN refresh_token_families f ON f.id = t.family_id
                    WHERE f.user_id = ? AND f.revoked_at IS NULL
                    """, Integer.class, registration.userId())).isZero();
        } finally {
            executor.shutdownNow();
        }
    }

    private HttpResponse<String> logoutRequest(
            String refreshCookie, String origin, String csrfHeader) throws Exception {
        HttpRequest.Builder builder = request("/api/v1/auth/logout")
                .POST(HttpRequest.BodyPublishers.noBody());
        if (origin != null) {
            builder.header("Origin", origin);
        }
        if (csrfHeader != null) {
            builder.header("X-CSRF-Header", csrfHeader);
        }
        if (refreshCookie != null) {
            builder.header("Cookie", "recipehub_refresh=" + refreshCookie);
        }
        return send(builder);
    }

    private HttpResponse<String> logoutAllRequest(String accessToken) throws Exception {
        return send(request("/api/v1/auth/logout-all")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(accessToken))
                .POST(HttpRequest.BodyPublishers.noBody()));
    }

    private Registration register() throws Exception {
        String email = "logout-" + UUID.randomUUID() + "@example.com";
        String body = """
                {
                  "displayName": "Logout User",
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, VALID_PASSWORD);
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/register"))
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode json = objectMapper.readTree(response.body());
        UUID userId = UUID.fromString(json.get("user").get("id").asString());
        String accessToken = json.get("accessToken").asString();
        String setCookie = response.headers().allValues("Set-Cookie").get(0);
        String refreshCookie = cookieValue(setCookie);
        UUID familyId = jdbc.queryForObject(
                "SELECT id FROM refresh_token_families WHERE user_id = ?", UUID.class, userId);
        return new Registration(userId, email, familyId, refreshCookie, accessToken);
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        String body = """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
        return client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> refresh(String refreshCookie) throws Exception {
        HttpRequest.Builder builder = request("/api/v1/auth/refresh")
                .header("Origin", ALLOWED_ORIGIN)
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody());
        if (refreshCookie != null) {
            builder.header("Cookie", "recipehub_refresh=" + refreshCookie);
        }
        return send(builder);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder().uri(URI.create("http://127.0.0.1:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String cookieValue(String setCookie) {
        return setCookie.substring(
                "recipehub_refresh=".length(),
                setCookie.indexOf(';'));
    }

    private String sha256Hex(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private Map<String, Object> tokenByHash(String hash) {
        return jdbc.queryForMap("""
                SELECT id, family_id, token_hash, created_at, expires_at, revoked_at,
                       replaced_by_id
                FROM refresh_tokens
                WHERE token_hash = ?
                """, hash);
    }

    private Instant familyExpires(UUID familyId) {
        Timestamp timestamp = jdbc.queryForObject(
                "SELECT expires_at FROM refresh_token_families WHERE id = ?",
                Timestamp.class,
                familyId);
        return timestamp.toInstant();
    }

    private Instant familyRevokedAt(UUID familyId) {
        Timestamp timestamp = jdbc.queryForObject(
                "SELECT revoked_at FROM refresh_token_families WHERE id = ?",
                Timestamp.class,
                familyId);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private Instant instant(Object value) {
        return ((Timestamp) value).toInstant();
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    private int ungrantedLocks() {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class);
        return count == null ? 0 : count;
    }

    private void awaitCondition(String description, BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Timed out waiting for " + description);
    }

    private void assertClearingCookie(HttpResponse<String> response) {
        List<String> setCookies = response.headers().allValues("Set-Cookie");
        assertThat(setCookies).hasSize(1);
        String setCookie = setCookies.get(0);
        assertThat(setCookie).startsWith("recipehub_refresh=;");
        assertThat(setCookie).contains("Path=/api/v1/auth");
        assertThat(setCookie).contains("HttpOnly");
        assertThat(setCookie).contains("SameSite=Strict");
        assertThat(setCookie).contains("Max-Age=0");
    }

    private record Registration(
            UUID userId,
            String email,
            UUID familyId,
            String refreshCookie,
            String accessToken) {
    }
}
