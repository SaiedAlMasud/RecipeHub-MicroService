package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
class RefreshTests {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String VALID_PASSWORD = "correct horse battery";
    private static final Pattern MAX_AGE = Pattern.compile("Max-Age=(\\d+)");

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
    void successfulRotationRevokesPredecessorLinksSuccessorAndReturnsNewTokens(
            CapturedOutput output) throws Exception {
        Registration registration = register();
        String oldCookie = registration.refreshCookie();
        Instant familyExpiresBefore = familyExpires(registration.familyId());

        HttpResponse<String> response = refresh(oldCookie);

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
        assertThat(json.get("user").get("id").asString())
                .isEqualTo(registration.userId().toString());
        assertThat(json.get("user").get("email").asString())
                .isEqualTo(registration.email());

        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(registration.userId().toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ROLE_USER");

        List<String> setCookies = response.headers().allValues("Set-Cookie");
        assertThat(setCookies).hasSize(1);
        String setCookie = setCookies.get(0);
        assertThat(setCookie).contains("Path=/api/v1/auth");
        assertThat(setCookie).contains("HttpOnly");
        assertThat(setCookie).contains("Secure");
        assertThat(setCookie).contains("SameSite=Strict");
        long maxAge = maxAgeSeconds(setCookie);
        assertThat(maxAge).isBetween(604790L, 604800L);
        String newCookie = cookieValue(setCookie);
        assertThat(newCookie).isNotBlank().isNotEqualTo(oldCookie);

        assertThat(response.body())
                .doesNotContain(oldCookie)
                .doesNotContain(newCookie)
                .doesNotContain("refreshToken");
        assertThat(output.getAll())
                .doesNotContain(oldCookie)
                .doesNotContain(newCookie);

        assertThat(familyExpires(registration.familyId())).isEqualTo(familyExpiresBefore);
        Map<String, Object> oldToken = tokenByHash(sha256Hex(oldCookie));
        Map<String, Object> newToken = tokenByHash(sha256Hex(newCookie));
        assertThat(oldToken.get("family_id")).isEqualTo(registration.familyId());
        assertThat(oldToken.get("revoked_at")).isNotNull();
        assertThat(oldToken.get("replaced_by_id")).isEqualTo(newToken.get("id"));
        assertThat(newToken.get("family_id")).isEqualTo(registration.familyId());
        assertThat(newToken.get("revoked_at")).isNull();
        assertThat(newToken.get("replaced_by_id")).isNull();
        Instant newTokenExpires = instant(newToken.get("expires_at"));
        assertThat(newTokenExpires).isBeforeOrEqualTo(familyExpiresBefore);
        assertThat(Duration.between(Instant.now(), newTokenExpires).toSeconds())
                .isBetween(maxAge - 2, maxAge + 2);
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(2);
    }

    @Test
    void immediatePredecessorWithinGraceGets409WithoutTokenCookieOrStateChanges()
            throws Exception {
        Registration registration = register();
        HttpResponse<String> rotated = refresh(registration.refreshCookie());
        assertThat(rotated.statusCode()).isEqualTo(200);
        String successorCookie = cookieValue(rotated.headers().allValues("Set-Cookie").get(0));
        Map<String, Object> predecessorBefore = tokenByHash(sha256Hex(registration.refreshCookie()));
        Instant predecessorRevokedAtBefore = instant(predecessorBefore.get("revoked_at"));

        HttpResponse<String> conflict = refresh(registration.refreshCookie());

        assertEnvelope(conflict, 409, "REFRESH_CONFLICT");
        assertThat(conflict.headers().firstValue("Retry-After")).isPresent();
        assertThat(conflict.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(conflict.body())
                .doesNotContain("accessToken")
                .doesNotContain(registration.refreshCookie())
                .doesNotContain(successorCookie);
        assertThat(familyRevokedAt(registration.familyId())).isNull();

        Map<String, Object> predecessorAfter = tokenByHash(sha256Hex(registration.refreshCookie()));
        assertThat(instant(predecessorAfter.get("revoked_at")))
                .isEqualTo(predecessorRevokedAtBefore);
        assertThat(predecessorAfter.get("replaced_by_id"))
                .isEqualTo(tokenByHash(sha256Hex(successorCookie)).get("id"));
        assertThat(tokenByHash(sha256Hex(successorCookie)).get("revoked_at")).isNull();
        assertThat(count("refresh_tokens")).isEqualTo(2);
        assertThat(count("refresh_token_families")).isEqualTo(1);
    }

    @Test
    void predecessorAfterGraceIsReuseAndRevocationIsCommittedDespite401() throws Exception {
        Registration registration = register();
        HttpResponse<String> rotated = refresh(registration.refreshCookie());
        assertThat(rotated.statusCode()).isEqualTo(200);
        String successorCookie = cookieValue(rotated.headers().allValues("Set-Cookie").get(0));
        jdbc.update(
                "UPDATE refresh_tokens SET revoked_at = ? WHERE token_hash = ?",
                Timestamp.from(Instant.now().minusSeconds(11)),
                sha256Hex(registration.refreshCookie()));

        HttpResponse<String> response = refresh(registration.refreshCookie());

        assertEnvelope(response, 401, "REFRESH_TOKEN_REUSED");
        assertClearingCookie(response);
        assertThat(response.body())
                .doesNotContain("accessToken")
                .doesNotContain(registration.refreshCookie())
                .doesNotContain(successorCookie);

        assertThat(familyRevokedAt(registration.familyId())).isNotNull();
        assertThat(tokenByHash(sha256Hex(registration.refreshCookie())).get("revoked_at"))
                .isNotNull();
        assertThat(tokenByHash(sha256Hex(successorCookie)).get("revoked_at")).isNull();
        assertThat(count("refresh_tokens")).isEqualTo(2);
        assertThat(count("refresh_token_families")).isEqualTo(1);
    }

    @Test
    void graceAppliesOnlyToImmediatePredecessorAndRetainedPredecessorsAreDetected()
            throws Exception {
        Registration registration = register();
        String tokenA = registration.refreshCookie();
        HttpResponse<String> first = refresh(tokenA);
        assertThat(first.statusCode()).isEqualTo(200);
        String tokenB = cookieValue(first.headers().allValues("Set-Cookie").get(0));
        HttpResponse<String> second = refresh(tokenB);
        assertThat(second.statusCode()).isEqualTo(200);
        String tokenC = cookieValue(second.headers().allValues("Set-Cookie").get(0));

        assertThat(count("refresh_tokens")).isEqualTo(3);
        Map<String, Object> rowA = tokenByHash(sha256Hex(tokenA));
        Map<String, Object> rowB = tokenByHash(sha256Hex(tokenB));
        Map<String, Object> rowC = tokenByHash(sha256Hex(tokenC));
        assertThat(rowA.get("replaced_by_id")).isEqualTo(rowB.get("id"));
        assertThat(rowB.get("replaced_by_id")).isEqualTo(rowC.get("id"));
        assertThat(rowC.get("replaced_by_id")).isNull();

        // A is within 10 seconds of revocation, but its successor B is no longer current.
        HttpResponse<String> response = refresh(tokenA);

        assertEnvelope(response, 401, "REFRESH_TOKEN_REUSED");
        assertClearingCookie(response);
        assertThat(familyRevokedAt(registration.familyId())).isNotNull();
        assertThat(count("refresh_tokens")).isEqualTo(3);
    }

    @Test
    void expiredTokenIsRejectedWithoutRotationAndClearsCookie() throws Exception {
        Registration registration = register();
        Instant now = Instant.now();
        jdbc.update("""
                UPDATE refresh_tokens
                SET created_at = ?, expires_at = ?
                WHERE token_hash = ?
                """,
                Timestamp.from(now.minus(Duration.ofDays(8))),
                Timestamp.from(now.minus(Duration.ofHours(1))),
                sha256Hex(registration.refreshCookie()));
        Instant familyExpiresBefore = familyExpires(registration.familyId());

        HttpResponse<String> response = refresh(registration.refreshCookie());

        assertEnvelope(response, 401, "INVALID_REFRESH_TOKEN");
        assertClearingCookie(response);
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(familyExpires(registration.familyId())).isEqualTo(familyExpiresBefore);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void expiredFamilyCannotRotateAndExpiryIsNotExtended() throws Exception {
        Registration registration = register();
        Instant now = Instant.now();
        jdbc.update("""
                UPDATE refresh_token_families
                SET created_at = ?, expires_at = ?
                WHERE id = ?
                """,
                Timestamp.from(now.minus(Duration.ofDays(31))),
                Timestamp.from(now.minus(Duration.ofMinutes(1))),
                registration.familyId());
        Instant familyExpiresBefore = familyExpires(registration.familyId());

        HttpResponse<String> response = refresh(registration.refreshCookie());

        assertEnvelope(response, 401, "INVALID_REFRESH_TOKEN");
        assertClearingCookie(response);
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(familyExpires(registration.familyId())).isEqualTo(familyExpiresBefore);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void revokedFamilyReturnsReuseAndClearsCookie() throws Exception {
        Registration registration = register();
        Instant revokedAt = Instant.parse("2026-12-01T10:15:30Z");
        jdbc.update("UPDATE refresh_token_families SET revoked_at = ? WHERE id = ?",
                Timestamp.from(revokedAt), registration.familyId());

        HttpResponse<String> response = refresh(registration.refreshCookie());

        assertEnvelope(response, 401, "REFRESH_TOKEN_REUSED");
        assertClearingCookie(response);
        assertThat(familyRevokedAt(registration.familyId())).isEqualTo(revokedAt);
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void disabledUserCannotRefreshAndCookieIsCleared() throws Exception {
        Registration registration = register();
        jdbc.update("UPDATE users SET enabled = false WHERE id = ?", registration.userId());

        HttpResponse<String> response = refresh(registration.refreshCookie());

        assertEnvelope(response, 401, "INVALID_REFRESH_TOKEN");
        assertClearingCookie(response);
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }

    @Test
    void missingAndMalformedRefreshCookiesReturnInvalidAndClearCookie() throws Exception {
        HttpResponse<String> missing = sendRefreshRequest(null);
        assertEnvelope(missing, 401, "INVALID_REFRESH_TOKEN");
        assertClearingCookie(missing);

        HttpResponse<String> blank = sendRefreshRequest("");
        assertEnvelope(blank, 401, "INVALID_REFRESH_TOKEN");
        assertClearingCookie(blank);

        HttpResponse<String> malformed = sendRefreshRequest("not-a-valid-refresh-token");
        assertEnvelope(malformed, 401, "INVALID_REFRESH_TOKEN");
        assertClearingCookie(malformed);

        assertThat(count("refresh_tokens")).isZero();
        assertThat(count("refresh_token_families")).isZero();
    }

    @Test
    void simultaneousRotationsAgainstPostgresHaveExactlyOneWinner() throws Exception {
        Registration registration = register();
        int threadCount = 4;
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Future<HttpResponse<String>>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    return refresh(registration.refreshCookie());
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<HttpResponse<String>> responses = new ArrayList<>();
            for (Future<HttpResponse<String>> future : futures) {
                responses.add(future.get(20, TimeUnit.SECONDS));
            }

            List<HttpResponse<String>> winners = responses.stream()
                    .filter(response -> response.statusCode() == 200)
                    .toList();
            List<HttpResponse<String>> conflicts = responses.stream()
                    .filter(response -> response.statusCode() == 409)
                    .toList();
            assertThat(winners).hasSize(1);
            assertThat(conflicts).hasSize(threadCount - 1);
            for (HttpResponse<String> conflict : conflicts) {
                assertEnvelope(conflict, 409, "REFRESH_CONFLICT");
                assertThat(conflict.headers().firstValue("Retry-After")).isPresent();
                assertThat(conflict.headers().allValues("Set-Cookie")).isEmpty();
            }
            assertThat(winners.get(0).headers().allValues("Set-Cookie")).hasSize(1);
        } finally {
            executor.shutdownNow();
        }

        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(2);
        assertThat(familyRevokedAt(registration.familyId())).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM refresh_tokens WHERE revoked_at IS NULL", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM refresh_tokens WHERE revoked_at IS NOT NULL "
                        + "AND replaced_by_id IS NOT NULL", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void rotationNearFamilyCapCapsSuccessorCookieAndNeverExtendsFamilyExpiry() throws Exception {
        Registration registration = register();
        Instant now = Instant.now();
        Instant familyExpiresAt = now.plus(Duration.ofDays(2)).plusSeconds(30)
                .truncatedTo(ChronoUnit.MICROS);
        jdbc.update("UPDATE refresh_token_families SET expires_at = ? WHERE id = ?",
                Timestamp.from(familyExpiresAt), registration.familyId());

        HttpResponse<String> response = refresh(registration.refreshCookie());

        assertThat(response.statusCode()).isEqualTo(200);
        String setCookie = response.headers().allValues("Set-Cookie").get(0);
        String newCookie = cookieValue(setCookie);
        long maxAge = maxAgeSeconds(setCookie);
        long secondsUntilFamilyExpiry = Duration.between(Instant.now(), familyExpiresAt).toSeconds();
        assertThat(maxAge).isBetween(secondsUntilFamilyExpiry - 3, secondsUntilFamilyExpiry + 1);

        assertThat(familyExpires(registration.familyId())).isEqualTo(familyExpiresAt);
        Map<String, Object> newToken = tokenByHash(sha256Hex(newCookie));
        assertThat(instant(newToken.get("expires_at"))).isEqualTo(familyExpiresAt);
    }

    private Registration register() throws Exception {
        String email = "refresh-" + UUID.randomUUID() + "@example.com";
        String body = """
                {
                  "displayName": "Refresh User",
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
        UUID userId = UUID.fromString(objectMapper.readTree(response.body())
                .get("user").get("id").asString());
        String setCookie = response.headers().allValues("Set-Cookie").get(0);
        String refreshCookie = cookieValue(setCookie);
        UUID familyId = jdbc.queryForObject(
                "SELECT id FROM refresh_token_families WHERE user_id = ?", UUID.class, userId);
        return new Registration(userId, email, familyId, refreshCookie);
    }

    private HttpResponse<String> refresh(String refreshCookie) throws Exception {
        return sendRefreshRequest(refreshCookie);
    }

    private HttpResponse<String> sendRefreshRequest(String refreshCookie) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/refresh"))
                .header("Origin", ALLOWED_ORIGIN)
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody());
        if (refreshCookie != null) {
            builder.header("Cookie", "recipehub_refresh=" + refreshCookie);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String cookieValue(String setCookie) {
        return setCookie.substring(
                "recipehub_refresh=".length(),
                setCookie.indexOf(';'));
    }

    private long maxAgeSeconds(String setCookie) {
        Matcher matcher = MAX_AGE.matcher(setCookie);
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(1));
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

    private record Registration(
            UUID userId,
            String email,
            UUID familyId,
            String refreshCookie) {
    }
}
