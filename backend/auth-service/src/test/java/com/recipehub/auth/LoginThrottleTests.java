package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.recipehub.auth.throttle.LoginThrottleBucketType;
import com.recipehub.auth.throttle.LoginThrottleHasher;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@Tag("integration")
class LoginThrottleTests {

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
    private LoginThrottleHasher hasher;

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearAuthData() {
        jdbc.execute("""
                TRUNCATE TABLE login_throttle_buckets, refresh_tokens,
                    refresh_token_families, user_roles, users
                """);
    }

    @Test
    void emailIpBucketBlocksAfterFiveFailuresBeforePasswordAndHonorsWindowBoundary()
            throws Exception {
        String email = "throttle-eip@example.com";
        String ip = "203.0.113.10";
        register(email, VALID_PASSWORD);

        for (int attempt = 1; attempt <= 5; attempt++) {
            HttpResponse<String> response = login(email, "wrong password value", ip, null);
            assertEnvelope(response, 401, "INVALID_CREDENTIALS");
        }
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ip), 5);
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 5);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 5);

        Instant originalWindow = windowStarted(
                LoginThrottleBucketType.EMAIL_IP, hasher.emailIpKey(email, ip));
        clearInvocations(passwordEncoder);
        HttpResponse<String> blocked = login(email, VALID_PASSWORD, ip, null);
        assertRateLimited(blocked);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        assertThat(windowStarted(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ip))).isEqualTo(originalWindow);
        assertThat(bucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ip))).isEqualTo(5);
        assertThat(lastLoginAt(email)).isNull();
        assertThat(count("refresh_token_families")).isEqualTo(1);
        assertThat(count("refresh_tokens")).isEqualTo(1);

        jdbc.update("""
                UPDATE login_throttle_buckets
                SET window_started_at = now() - interval '14 minutes 59 seconds'
                """);
        HttpResponse<String> nearBoundary = login(email, VALID_PASSWORD, ip, null);
        assertRateLimited(nearBoundary);
        long retryAfter = Long.parseLong(
                nearBoundary.headers().firstValue("Retry-After").orElseThrow());
        assertThat(retryAfter).isBetween(1L, 3L);

        jdbc.update("""
                UPDATE login_throttle_buckets
                SET window_started_at = now() - interval '15 minutes 1 second'
                """);
        HttpResponse<String> afterExpiry = login(email, VALID_PASSWORD, ip, null);
        assertThat(afterExpiry.statusCode()).isEqualTo(200);
        assertThat(count("login_throttle_buckets")).isZero();
    }

    @Test
    void emailBucketAccumulatesAcrossIpsAndBlocksAtThirty() throws Exception {
        String email = "throttle-email@example.com";
        String ipA = "203.0.113.11";
        String ipB = "203.0.113.12";
        String ipC = "203.0.113.13";
        String ipD = "203.0.113.14";
        register(email, VALID_PASSWORD);

        assertEnvelope(login(email, "wrong password value", ipA, null),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(email, "wrong password value", ipB, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 2);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipA), 1);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipB), 1);

        jdbc.update("""
                UPDATE login_throttle_buckets
                SET failure_count = 29
                WHERE bucket_type = 'EMAIL' AND key_hash = ?
                """, hasher.emailKey(email));
        assertEnvelope(login(email, "wrong password value", ipC, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 30);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipC), 1);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ipC), 1);

        clearInvocations(passwordEncoder);
        HttpResponse<String> blockedFromNewIp = login(email, VALID_PASSWORD, ipD, null);
        assertRateLimited(blockedFromNewIp);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 30);
        assertThat(bucketRow(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipD))).isNull();
        assertThat(bucketRow(LoginThrottleBucketType.IP, hasher.ipKey(ipD))).isNull();
    }

    @Test
    void ipBucketAccumulatesAcrossEmailsAndBlocksAtTwenty() throws Exception {
        String ip = "198.51.100.30";
        String emailOne = "ip-limit-one@example.com";
        String emailTwo = "ip-limit-two@example.com";
        seedBucket(LoginThrottleBucketType.IP, hasher.ipKey(ip), Instant.now(), 19);

        assertEnvelope(login(emailOne, "wrong password value", ip, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 20);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(emailOne, ip), 1);
        assertBucketCount(LoginThrottleBucketType.EMAIL,
                hasher.emailKey(emailOne), 1);

        clearInvocations(passwordEncoder);
        HttpResponse<String> blocked = login(emailTwo, "wrong password value", ip, null);
        assertRateLimited(blocked);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 20);
        assertThat(bucketRow(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(emailTwo, ip))).isNull();
        assertThat(bucketRow(LoginThrottleBucketType.EMAIL,
                hasher.emailKey(emailTwo))).isNull();
    }

    @Test
    void disabledUnknownAndWrongPasswordFailuresAllCountAndOnlyKeyedHashesAreStored()
            throws Exception {
        String wrongPasswordEmail = "count-wrong@example.com";
        String disabledEmail = "count-disabled@example.com";
        String unknownEmail = "count-unknown@example.com";
        String ip = "198.51.100.40";
        register(wrongPasswordEmail, VALID_PASSWORD);
        UUID disabledUserId = register(disabledEmail, VALID_PASSWORD);
        jdbc.update("UPDATE users SET enabled = false WHERE id = ?", disabledUserId);

        assertEnvelope(login(wrongPasswordEmail, "wrong password value", ip, null),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(disabledEmail, VALID_PASSWORD, ip, null),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(unknownEmail, VALID_PASSWORD, ip, null),
                401, "INVALID_CREDENTIALS");

        for (String email : List.of(wrongPasswordEmail, disabledEmail, unknownEmail)) {
            assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                    hasher.emailIpKey(email, ip), 1);
            assertBucketCount(LoginThrottleBucketType.EMAIL,
                    hasher.emailKey(email), 1);
        }
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 3);
        assertThat(count("login_throttle_buckets")).isEqualTo(7);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM login_throttle_buckets");
        for (Map<String, Object> row : rows) {
            String keyHash = (String) row.get("key_hash");
            assertThat(keyHash).matches("[0-9a-f]{64}");
            assertThat(keyHash)
                    .isNotEqualTo(wrongPasswordEmail)
                    .isNotEqualTo(disabledEmail)
                    .isNotEqualTo(unknownEmail)
                    .isNotEqualTo(ip);
            for (Object value : row.values()) {
                String text = String.valueOf(value);
                assertThat(text)
                        .doesNotContain(wrongPasswordEmail)
                        .doesNotContain(disabledEmail)
                        .doesNotContain(unknownEmail)
                        .doesNotContain(ip);
            }
        }
    }

    @Test
    void successfulLoginResetsEmailAndEmailIpButNotIpBucket() throws Exception {
        String email = "reset-rules@example.com";
        String ipA = "203.0.113.21";
        String ipB = "203.0.113.22";
        String ipC = "203.0.113.23";
        register(email, VALID_PASSWORD);

        assertEnvelope(login(email, "wrong password value", ipA, null),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(email, "wrong password value", ipA, null),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(email, "wrong password value", ipB, null),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(email, "wrong password value", ipB, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 4);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipA), 2);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ipA), 2);

        assertThat(login(email, VALID_PASSWORD, ipA, null).statusCode()).isEqualTo(200);

        assertThat(bucketRow(LoginThrottleBucketType.EMAIL,
                hasher.emailKey(email))).isNull();
        assertThat(bucketRow(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipA))).isNull();
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipB), 2);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ipA), 2);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ipB), 2);

        assertEnvelope(login(email, "wrong password value", ipC, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 1);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipC), 1);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ipC), 1);

        assertEnvelope(login(email, "wrong password value", ipA, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 2);
        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ipA), 1);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ipA), 3);
    }

    @Test
    void successfulLoginDoesNotResetIpBucket() throws Exception {
        String email = "ip-not-reset@example.com";
        String ip = "198.51.100.50";
        register(email, VALID_PASSWORD);
        seedBucket(LoginThrottleBucketType.IP, hasher.ipKey(ip), Instant.now(), 19);

        assertThat(login(email, VALID_PASSWORD, ip, null).statusCode()).isEqualTo(200);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 19);
        assertThat(bucketRow(LoginThrottleBucketType.EMAIL,
                hasher.emailKey(email))).isNull();
        assertThat(bucketRow(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ip))).isNull();

        assertEnvelope(login("another-account@example.com", "wrong password value", ip, null),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 20);

        HttpResponse<String> blocked = login(
                "third-account@example.com", "wrong password value", ip, null);
        assertRateLimited(blocked);
    }

    @Test
    void concurrentFailuresRespectThresholdAndDoNotLoseUpdates() throws Exception {
        String email = "concurrent-throttle@example.com";
        String ip = "203.0.113.30";
        register(email, VALID_PASSWORD);

        int attempts = 6;
        CountDownLatch ready = new CountDownLatch(attempts);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(attempts);
        List<Future<HttpResponse<String>>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < attempts; index++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    return login(email, "wrong password value", ip, null);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (Future<HttpResponse<String>> future : futures) {
                responses.add(future.get(30, TimeUnit.SECONDS));
            }

            assertThat(responses).filteredOn(
                    response -> response.statusCode() == 401).hasSize(5);
            assertThat(responses).filteredOn(
                    response -> response.statusCode() == 429).hasSize(1);
            HttpResponse<String> rateLimited = responses.stream()
                    .filter(response -> response.statusCode() == 429)
                    .findFirst()
                    .orElseThrow();
            assertRateLimited(rateLimited);
        } finally {
            executor.shutdownNow();
        }

        assertBucketCount(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(email, ip), 5);
        assertBucketCount(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), 5);
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(ip), 5);
    }

    @Test
    void forgedForwardingHeadersDoNotChooseBucket() throws Exception {
        String email = "forwarding@example.com";
        String trustedIp = "203.0.113.40";
        String forgedIpOne = "198.51.100.61";
        String forgedIpTwo = "198.51.100.62";

        assertEnvelope(login(email, "wrong password value", trustedIp, forgedIpOne),
                401, "INVALID_CREDENTIALS");
        assertEnvelope(login(email, "wrong password value", trustedIp,
                forgedIpTwo + ", 203.0.113.99"), 401, "INVALID_CREDENTIALS");

        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey(trustedIp), 2);
        assertThat(bucketRow(LoginThrottleBucketType.IP, hasher.ipKey(forgedIpOne)))
                .isNull();
        assertThat(bucketRow(LoginThrottleBucketType.IP, hasher.ipKey(forgedIpTwo)))
                .isNull();
        assertThat(bucketRow(LoginThrottleBucketType.IP, hasher.ipKey("203.0.113.99")))
                .isNull();

        String forgedFallback = "198.51.100.70";
        assertEnvelope(login(email, "wrong password value", null, forgedFallback),
                401, "INVALID_CREDENTIALS");
        assertBucketCount(LoginThrottleBucketType.IP, hasher.ipKey("127.0.0.1"), 1);
        assertThat(bucketRow(LoginThrottleBucketType.IP,
                hasher.ipKey(forgedFallback))).isNull();
    }

    @Test
    void expiredBucketsDoNotBlockAndAreCleanedUpOpportunistically() throws Exception {
        String email = "cleanup@example.com";
        String ip = "203.0.113.50";
        String oldEmail = "old-account@example.com";
        String oldIp = "198.51.100.80";
        register(email, VALID_PASSWORD);

        Instant expired = Instant.now().minus(Duration.ofMinutes(16));
        seedBucket(LoginThrottleBucketType.EMAIL_IP, hasher.emailIpKey(email, ip), expired, 5);
        seedBucket(LoginThrottleBucketType.EMAIL, hasher.emailKey(email), expired, 30);
        seedBucket(LoginThrottleBucketType.IP, hasher.ipKey(ip), expired, 20);
        seedBucket(LoginThrottleBucketType.EMAIL_IP,
                hasher.emailIpKey(oldEmail, oldIp), expired, 5);

        assertThat(login(email, VALID_PASSWORD, ip, null).statusCode()).isEqualTo(200);
        assertThat(count("login_throttle_buckets")).isZero();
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

    private HttpResponse<String> login(
            String email,
            String password,
            String realIp,
            String forwardedFor) throws Exception {
        String body = """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                .header("Origin", ALLOWED_ORIGIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (realIp != null) {
            builder.header("X-Real-IP", realIp);
        }
        if (forwardedFor != null) {
            builder.header("X-Forwarded-For", forwardedFor);
        }
        return send(builder);
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void seedBucket(
            LoginThrottleBucketType type,
            String keyHash,
            Instant windowStarted,
            int failureCount) {
        jdbc.update("""
                INSERT INTO login_throttle_buckets
                    (bucket_type, key_hash, window_started_at, failure_count)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (bucket_type, key_hash) DO UPDATE SET
                    window_started_at = EXCLUDED.window_started_at,
                    failure_count = EXCLUDED.failure_count,
                    updated_at = now()
                """, type.name(), keyHash, Timestamp.from(windowStarted), failureCount);
    }

    private Map<String, Object> bucketRow(LoginThrottleBucketType type, String keyHash) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT bucket_type, key_hash, window_started_at, failure_count
                FROM login_throttle_buckets
                WHERE bucket_type = ? AND key_hash = ?
                """, type.name(), keyHash);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private int bucketCount(LoginThrottleBucketType type, String keyHash) {
        Map<String, Object> row = bucketRow(type, keyHash);
        return row == null ? 0 : ((Number) row.get("failure_count")).intValue();
    }

    private Instant windowStarted(LoginThrottleBucketType type, String keyHash) {
        Map<String, Object> row = bucketRow(type, keyHash);
        assertThat(row).isNotNull();
        return ((Timestamp) row.get("window_started_at")).toInstant();
    }

    private void assertBucketCount(
            LoginThrottleBucketType type,
            String keyHash,
            int expected) {
        assertThat(bucketCount(type, keyHash)).isEqualTo(expected);
    }

    private Instant lastLoginAt(String email) {
        Timestamp timestamp = jdbc.queryForObject(
                "SELECT last_login_at FROM users WHERE email = ?",
                Timestamp.class, email);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    private void assertRateLimited(HttpResponse<String> response) throws Exception {
        assertEnvelope(response, 429, "RATE_LIMITED");
        assertThat(response.headers().firstValue("Retry-After")).isPresent();
        long retryAfter = Long.parseLong(
                response.headers().firstValue("Retry-After").orElseThrow());
        assertThat(retryAfter).isBetween(1L, 900L);
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        JsonNode json = objectMapper.readTree(response.body());
        assertThat(json.get("message").asString()).isEqualTo("Too many requests");
        assertThat(json.has("details")).isFalse();
        assertThat(json.size()).isEqualTo(6);
        assertThat(response.body())
                .doesNotContain("wrong password value")
                .doesNotContain(VALID_PASSWORD);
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
