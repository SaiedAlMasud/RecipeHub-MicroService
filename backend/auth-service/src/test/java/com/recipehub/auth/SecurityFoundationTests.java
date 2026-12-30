package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.recipehub.auth.jwt.AuthJwtProperties;
import com.recipehub.auth.jwt.JwtKeyMaterial;
import com.recipehub.auth.jwt.TokenIssuer;
import com.recipehub.auth.security.SecurityTestConfig;
import com.recipehub.testsupport.SecurityTestController;
import com.recipehub.auth.user.Role;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class, SecurityTestConfig.class})
@Tag("integration")
class SecurityFoundationTests {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TokenIssuer tokenIssuer;

    @Autowired
    private AuthJwtProperties jwtProperties;

    @Autowired
    private JwtKeyMaterial keyMaterial;

    @Autowired
    private SecurityTestController fixture;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void missingTokenReturnsCanonicalAuthenticationRequiredEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/security/protected")
                .header("X-Request-Id", "missing-token-request")
                .GET());

        assertEnvelope(response, 401, "AUTHENTICATION_REQUIRED");
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
        assertThat(response.headers().firstValue("X-Request-Id"))
                .hasValue("missing-token-request");
        assertThat(response.body()).contains("\"requestId\":\"missing-token-request\"");
    }

    @Test
    void validTokenProvidesAuthenticatedIdentity() throws Exception {
        HttpResponse<String> response = send(request("/test/security/protected")
                .header("Authorization", bearer(userToken()))
                .header("X-Request-Id", "valid-token-request")
                .GET());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"subject\":");
        assertThat(response.headers().firstValue("X-Request-Id"))
                .hasValue("valid-token-request");
    }

    @Test
    void malformedTamperedAndExpiredTokensReturnCanonicalEnvelopes() throws Exception {
        HttpResponse<String> malformed = send(request("/test/security/protected")
                .header("Authorization", "Bearer not-a-jwt")
                .GET());
        assertEnvelope(malformed, 401, "INVALID_TOKEN");
        assertThat(malformed.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value)
                        .contains("Bearer")
                        .contains("invalid_token"));

        HttpResponse<String> tampered = send(request("/test/security/protected")
                .header("Authorization", "Bearer " + tamperedToken())
                .GET());
        assertEnvelope(tampered, 401, "INVALID_TOKEN");
        assertThat(tampered.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value)
                        .contains("Bearer")
                        .contains("invalid_token"));

        HttpResponse<String> expired = send(request("/test/security/protected")
                .header("Authorization", bearer(expiredToken()))
                .GET());
        assertEnvelope(expired, 401, "TOKEN_EXPIRED");
        assertThat(expired.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value)
                        .contains("Bearer")
                        .contains("invalid_token"));
    }

    @Test
    void insufficientAuthorityAndMethodSecurityDenialsReturnCanonical403() throws Exception {
        HttpResponse<String> endpointDenied = send(request("/test/security/admin")
                .header("Authorization", bearer(userToken()))
                .GET());
        assertEnvelope(endpointDenied, 403, "FORBIDDEN");

        HttpResponse<String> methodDenied = send(request("/test/security/service-admin")
                .header("Authorization", bearer(userToken()))
                .GET());
        assertEnvelope(methodDenied, 403, "FORBIDDEN");

        HttpResponse<String> adminAllowed = send(request("/test/security/service-admin")
                .header("Authorization", bearer(adminToken()))
                .GET());
        assertThat(adminAllowed.statusCode()).isEqualTo(200);
        assertThat(adminAllowed.body()).contains("\"result\":\"admin\"");
    }

    @Test
    void securityExceptionsRaisedInsideControllersUseCanonicalEnvelopes() throws Exception {
        HttpResponse<String> denied = send(request("/test/security/denied")
                .header("Authorization", bearer(userToken()))
                .GET());
        assertEnvelope(denied, 403, "FORBIDDEN");

        HttpResponse<String> authFailure = send(request("/test/security/authentication-failure")
                .header("Authorization", bearer(userToken()))
                .GET());
        assertEnvelope(authFailure, 401, "AUTHENTICATION_REQUIRED");
        assertThat(authFailure.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
    }

    @Test
    void errorDispatchReturnsCanonicalEnvelopeNotDefaultErrorPageOr500() throws Exception {
        HttpResponse<String> response = send(request("/test/security/error-dispatch")
                .header("Authorization", bearer(userToken()))
                .header("Origin", ALLOWED_ORIGIN)
                .header("X-Request-Id", "error-dispatch-request")
                .POST(HttpRequest.BodyPublishers.noBody()));

        assertEnvelope(response, 403, "FORBIDDEN");
        assertThat(response.body()).contains("\"path\":\"/test/security/error-dispatch\"");
        assertThat(response.headers().firstValue("X-Request-Id"))
                .hasValue("error-dispatch-request");
        assertThat(response.body()).contains("\"requestId\":\"error-dispatch-request\"");
    }

    @Test
    void unsafeRequestsRequireExactAllowedOriginAndRejectedRequestsDoNotChangeState() throws Exception {
        int before = fixture.mutateCount();

        HttpResponse<String> missingOrigin = send(request("/test/security/mutate")
                .header("Authorization", bearer(userToken()))
                .header("X-Request-Id", "missing-origin-1")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(missingOrigin, 403, "CSRF_ORIGIN_INVALID");
        assertThat(missingOrigin.headers().firstValue("X-Request-Id"))
                .hasValue("missing-origin-1");
        assertThat(missingOrigin.body()).contains("\"requestId\":\"missing-origin-1\"");
        assertThat(fixture.mutateCount()).isEqualTo(before);

        for (String badOrigin : List.of(
                "http://evil.example",
                "null",
                "http://localhost:5173/",
                "http://localhost:5173.evil.example")) {
            HttpResponse<String> rejected = send(request("/test/security/mutate")
                    .header("Authorization", bearer(userToken()))
                    .header("Origin", badOrigin)
                    .POST(HttpRequest.BodyPublishers.noBody()));
            assertEnvelope(rejected, 403, "CSRF_ORIGIN_INVALID");
            assertThat(fixture.mutateCount()).isEqualTo(before);
        }

        HttpResponse<String> allowed = send(request("/test/security/mutate")
                .header("Authorization", bearer(userToken()))
                .header("Origin", ALLOWED_ORIGIN)
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(fixture.mutateCount()).isEqualTo(before + 1);
    }

    @Test
    void safeMethodsAndOptionsAreExemptFromOriginAndCsrfChecks() throws Exception {
        HttpResponse<String> safeGet = send(request("/test/security/protected")
                .header("Authorization", bearer(userToken()))
                .GET());
        assertThat(safeGet.statusCode()).isEqualTo(200);

        HttpResponse<String> options = send(request("/api/v1/auth/refresh")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()));
        assertThat(options.statusCode()).isNotEqualTo(403);
        assertThat(options.body()).doesNotContain("CSRF_ORIGIN_INVALID");
    }

    @Test
    void refreshRequiresCsrfHeaderAndRejectsBypassAttemptsWithoutStateOrCookieChanges()
            throws Exception {
        String email = "refresh-guard-" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> registered = send(request("/api/v1/auth/register")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"displayName":"Refresh Guard","email":"%s","password":"correct horse battery"}
                        """.formatted(email))));
        assertThat(registered.statusCode()).isEqualTo(201);
        String setCookie = registered.headers().allValues("Set-Cookie").get(0);
        String refreshCookie = setCookie.substring(
                "recipehub_refresh=".length(), setCookie.indexOf(';'));
        int before = familyCount();

        HttpResponse<String> missingHeader = send(refreshRequest(refreshCookie, null, null));
        assertEnvelope(missingHeader, 403, "CSRF_HEADER_MISSING");
        assertThat(missingHeader.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> wrongHeader = send(refreshRequest(refreshCookie, "0", null));
        assertEnvelope(wrongHeader, 403, "CSRF_HEADER_MISSING");
        assertThat(wrongHeader.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> forgedTokenHeader = send(refreshRequest(refreshCookie, null, true));
        assertEnvelope(forgedTokenHeader, 403, "CSRF_HEADER_MISSING");
        assertThat(forgedTokenHeader.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> missingOrigin = send(request("/api/v1/auth/refresh")
                .header("Cookie", "recipehub_refresh=" + refreshCookie)
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(missingOrigin, 403, "CSRF_ORIGIN_INVALID");
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> wrongOrigin = send(request("/api/v1/auth/refresh")
                .header("Origin", "http://evil.example")
                .header("Cookie", "recipehub_refresh=" + refreshCookie)
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(wrongOrigin, 403, "CSRF_ORIGIN_INVALID");
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> bearerDoesNotBypass = send(request("/api/v1/auth/refresh")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(userToken()))
                .header("Cookie", "recipehub_refresh=" + refreshCookie)
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(bearerDoesNotBypass, 403, "CSRF_HEADER_MISSING");
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> trailingSlashBypass = send(request("/api/v1/auth/refresh/")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=" + refreshCookie)
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(trailingSlashBypass, 403, "CSRF_HEADER_MISSING");
        assertThat(familyCount()).isEqualTo(before);

        HttpResponse<String> valid = send(refreshRequest(refreshCookie, "1", null));
        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(valid.headers().firstValue("Set-Cookie")).isPresent();
        assertThat(familyCount()).isEqualTo(before);
    }

    @Test
    void logoutRequiresCsrfHeaderAndRejectedRequestDoesNotClearCookie() throws Exception {
        HttpResponse<String> missingHeader = send(request("/api/v1/auth/logout")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(missingHeader, 403, "CSRF_HEADER_MISSING");
        assertThat(missingHeader.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> missingOrigin = send(request("/api/v1/auth/logout")
                .header("Cookie", "recipehub_refresh=current")
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(missingOrigin, 403, "CSRF_ORIGIN_INVALID");
        assertThat(missingOrigin.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> valid = send(request("/api/v1/auth/logout")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(valid.statusCode()).isEqualTo(204);
        assertThat(valid.headers().firstValue("Set-Cookie")).isPresent();
    }

    @Test
    void invalidBearerOnPublicAuthEndpointStillReturnsCanonical401WithoutStateChange() throws Exception {
        int before = jdbc.queryForObject("SELECT count(*) FROM refresh_token_families", Integer.class);
        HttpResponse<String> response = send(request("/api/v1/auth/login")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer not-a-jwt")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email":"public-token@example.com","password":"correct horse battery"}
                        """)));
        assertEnvelope(response, 401, "INVALID_TOKEN");
        assertThat(response.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value)
                        .contains("Bearer")
                        .contains("invalid_token"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token_families", Integer.class))
                .isEqualTo(before);
    }

    @Test
    void otherUnsafeMethodsRequireCsrfOnlyWhenCookieAuthenticatedAndNotBearerOnly() throws Exception {
        int before = fixture.mutateCount();

        HttpResponse<String> bearerOnly = send(request("/test/security/mutate")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(userToken()))
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(bearerOnly.statusCode()).isEqualTo(200);

        HttpResponse<String> cookieOnly = send(request("/test/security/mutate")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(cookieOnly, 403, "CSRF_HEADER_MISSING");
        assertThat(fixture.mutateCount()).isEqualTo(before + 1);

        HttpResponse<String> cookieAndBearerWithoutHeader = send(request("/test/security/mutate")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Authorization", bearer(userToken()))
                .header("Cookie", "recipehub_refresh=current")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(cookieAndBearerWithoutHeader, 403, "CSRF_HEADER_MISSING");
        assertThat(fixture.mutateCount()).isEqualTo(before + 1);

        HttpResponse<String> cookieWithHeader = send(request("/test/security/mutate")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .header("X-CSRF-Header", "1")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(cookieWithHeader, 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void loginAndRegistrationRequireJsonAndOriginButNotCsrfHeader() throws Exception {
        String registerEmail = "guard-" + UUID.randomUUID() + "@example.com";
        String password = "correct horse battery";
        String registerBody = """
                {"displayName":"Guard Test","email":"%s","password":"%s"}
                """.formatted(registerEmail, password);
        String loginBody = """
                {"email":"%s","password":"%s"}
                """.formatted(registerEmail, password);

        HttpResponse<String> validRegister = send(request("/api/v1/auth/register")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(registerBody)));
        assertThat(validRegister.statusCode()).isEqualTo(201);
        assertThat(validRegister.headers().firstValue("Set-Cookie")).isPresent();
        assertThat(userCount(registerEmail)).isEqualTo(1);

        HttpResponse<String> nonJsonLogin = send(request("/api/v1/auth/login")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("email=a")));
        assertEnvelope(nonJsonLogin, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertThat(lastLoginAt(registerEmail)).isNull();

        HttpResponse<String> missingContentTypeRegister = send(request("/api/v1/auth/register")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .POST(HttpRequest.BodyPublishers.ofString(registerBody)));
        assertEnvelope(missingContentTypeRegister, 415, "UNSUPPORTED_MEDIA_TYPE");
        assertThat(missingContentTypeRegister.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> missingOrigin = send(request("/api/v1/auth/register")
                .header("Cookie", "recipehub_refresh=current")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"displayName":"Missing Origin","email":"%s","password":"%s"}
                        """.formatted("missing-origin-" + UUID.randomUUID() + "@example.com", password))));
        assertEnvelope(missingOrigin, 403, "CSRF_ORIGIN_INVALID");
        assertThat(missingOrigin.headers().firstValue("Set-Cookie")).isEmpty();

        HttpResponse<String> missingOriginLogin = send(request("/api/v1/auth/login")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(loginBody)));
        assertEnvelope(missingOriginLogin, 403, "CSRF_ORIGIN_INVALID");
        assertThat(lastLoginAt(registerEmail)).isNull();

        HttpResponse<String> validLogin = send(request("/api/v1/auth/login")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=current")
                .header("Content-Type", "application/json;charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(loginBody)));
        assertThat(validLogin.statusCode()).isEqualTo(200);
        assertThat(validLogin.headers().firstValue("Set-Cookie")).isPresent();
        assertThat(lastLoginAt(registerEmail)).isNotNull();
    }

    private int userCount(String email) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE email = ?", Integer.class, email);
        return count == null ? 0 : count;
    }

    private java.time.Instant lastLoginAt(String email) {
        java.sql.Timestamp timestamp = jdbc.queryForObject(
                "SELECT last_login_at FROM users WHERE email = ?", java.sql.Timestamp.class, email);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private int familyCount() {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_token_families", Integer.class);
    }

    private HttpRequest.Builder refreshRequest(
            String refreshCookie, String csrfHeader, Boolean forgedHeader) {
        HttpRequest.Builder builder = request("/api/v1/auth/refresh")
                .header("Origin", ALLOWED_ORIGIN)
                .header("Cookie", "recipehub_refresh=" + refreshCookie);
        if (csrfHeader != null) {
            builder.header("X-CSRF-Header", csrfHeader);
        }
        if (Boolean.TRUE.equals(forgedHeader)) {
            builder.header("X-XSRF-TOKEN", "1");
            builder.header("X-CSRF-Token", "1");
        }
        return builder.POST(HttpRequest.BodyPublishers.ofString("_csrf=1"))
                .header("Content-Type", "application/x-www-form-urlencoded");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder().uri(URI.create("http://127.0.0.1:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String userToken() {
        return tokenIssuer.issue(UUID.randomUUID(), List.of(Role.ROLE_USER));
    }

    private String adminToken() {
        return tokenIssuer.issue(UUID.randomUUID(), List.of(Role.ROLE_ADMIN));
    }

    private String expiredToken() {
        Instant past = Instant.now().minus(Duration.ofHours(2));
        TokenIssuer pastIssuer = new TokenIssuer(
                jwtProperties, keyMaterial, Clock.fixed(past, ZoneOffset.UTC));
        return pastIssuer.issue(UUID.randomUUID(), List.of(Role.ROLE_USER));
    }

    private String tamperedToken() {
        String token = userToken();
        int signatureStart = token.lastIndexOf('.') + 1;
        char replacement = token.charAt(signatureStart) == 'A' ? 'B' : 'A';
        return token.substring(0, signatureStart)
                + replacement
                + token.substring(signatureStart + 1);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private void assertEnvelope(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.headers().firstValue("Cache-Control"))
                .isPresent()
                .get()
                .asString()
                .contains("no-store");
        assertThat(response.body())
                .contains("\"status\":" + status)
                .contains("\"code\":\"" + code + "\"")
                .contains("\"requestId\":")
                .doesNotContain("Exception")
                .doesNotContain("at com.recipehub")
                .doesNotContain("stackTrace");
    }
}
