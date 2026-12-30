package com.recipehub.interaction;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

import com.recipehub.testsupport.interaction.SecurityTestConfig;
import com.recipehub.testsupport.interaction.SecurityTestController;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, SecurityTestConfig.class})
@Tag("integration")
class JwtSecurityTests {

    private static final String HMAC_SECRET = "01234567890123456789012345678901";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TestJwtSupport.TestKeyMaterial testKeys;

    @Autowired
    private SecurityTestController fixture;

    @Test
    void validUserTokenProvidesIdentityAndNoSessionCookie() throws Exception {
        UUID subject = UUID.randomUUID();
        HttpResponse<String> response = send(request("/test/security/protected")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys, subject))
                .GET());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"subject\":\"" + subject + "\"");
        assertThat(response.headers().allValues("Set-Cookie"))
                .noneMatch(value -> value.contains("JSESSIONID"));
    }

    @Test
    void missingTokenAndIdentityHeadersNeverSubstituteForToken() throws Exception {
        HttpResponse<String> missing = send(request("/test/security/protected")
                .header("X-Request-Id", "missing-token")
                .GET());
        assertEnvelope(missing, 401, "AUTHENTICATION_REQUIRED");
        assertThat(missing.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
        assertThat(missing.headers().firstValue("X-Request-Id")).hasValue("missing-token");

        HttpResponse<String> spoofedHeaders = send(request("/test/security/protected")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User", UUID.randomUUID().toString())
                .header("X-Roles", "ROLE_ADMIN")
                .header("X-Role", "ROLE_ADMIN")
                .header("X-Authenticated-User", UUID.randomUUID().toString())
                .header("X-Forwarded-User", UUID.randomUUID().toString())
                .GET());
        assertEnvelope(spoofedHeaders, 401, "AUTHENTICATION_REQUIRED");

        HttpResponse<String> invalidWithIdentityHeaders = send(request("/test/security/protected")
                .header("Authorization", "Bearer not-a-jwt")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-Roles", "ROLE_ADMIN")
                .GET());
        assertEnvelope(invalidWithIdentityHeaders, 401, "INVALID_TOKEN");
    }

    @Test
    void invalidTokenMatrixReturnsCanonical401Envelopes() throws Exception {
        for (String token : invalidTokens()) {
            HttpResponse<String> response = send(request("/test/security/protected")
                    .header("Authorization", "Bearer " + token)
                    .GET());
            assertEnvelope(response, 401, "INVALID_TOKEN");
            assertThat(response.headers().firstValue("WWW-Authenticate"))
                    .hasValueSatisfying(value -> assertThat(value)
                            .contains("Bearer")
                            .contains("invalid_token"));
        }
    }

    @Test
    void expiredTokenReturnsCanonicalTokenExpiredEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/security/protected")
                .header("Authorization", "Bearer " + TestJwtSupport.expiredToken(testKeys))
                .GET());

        assertEnvelope(response, 401, "TOKEN_EXPIRED");
        assertThat(response.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value)
                        .contains("Bearer")
                        .contains("invalid_token"));
    }

    @Test
    void insufficientRoleAndMethodSecurityDenialsReturnCanonical403() throws Exception {
        HttpResponse<String> endpointDenied = send(request("/test/security/admin")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .GET());
        assertEnvelope(endpointDenied, 403, "FORBIDDEN");

        HttpResponse<String> methodDenied = send(request("/test/security/service-admin")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .GET());
        assertEnvelope(methodDenied, 403, "FORBIDDEN");

        HttpResponse<String> identityHeaderCannotElevate = send(request("/test/security/admin")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .header("X-Roles", "ROLE_ADMIN")
                .GET());
        assertEnvelope(identityHeaderCannotElevate, 403, "FORBIDDEN");

        HttpResponse<String> adminAllowed = send(request("/test/security/service-admin")
                .header("Authorization", "Bearer " + TestJwtSupport.adminToken(testKeys))
                .GET());
        assertThat(adminAllowed.statusCode()).isEqualTo(200);
        assertThat(adminAllowed.body()).contains("\"result\":\"admin\"");
    }

    @Test
    void securityExceptionsAndErrorDispatchUseCanonicalEnvelopesNot500() throws Exception {
        HttpResponse<String> denied = send(request("/test/security/denied")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .GET());
        assertEnvelope(denied, 403, "FORBIDDEN");

        HttpResponse<String> authFailure = send(request("/test/security/authentication-failure")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .GET());
        assertEnvelope(authFailure, 401, "AUTHENTICATION_REQUIRED");
        assertThat(authFailure.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");

        HttpResponse<String> errorDispatch = send(request("/test/security/error-dispatch")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .header("X-Request-Id", "error-dispatch")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEnvelope(errorDispatch, 403, "FORBIDDEN");
        assertThat(errorDispatch.headers().firstValue("X-Request-Id")).hasValue("error-dispatch");
        assertThat(errorDispatch.body()).contains("\"requestId\":\"error-dispatch\"");
    }

    @Test
    void bearerEndpointsDoNotRequireOriginOrCsrfHeaders() throws Exception {
        int before = fixture.mutateCount();
        HttpResponse<String> response = send(request("/test/security/mutate")
                .header("Authorization", "Bearer " + TestJwtSupport.userToken(testKeys))
                .POST(HttpRequest.BodyPublishers.noBody()));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(fixture.mutateCount()).isEqualTo(before + 1);
    }

    private List<String> invalidTokens() throws Exception {
        Instant now = Instant.now();
        KeyPair otherPair = TestJwtSupport.generateKeyPair();

        SignedJWT hmac = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(testKeys.kid())
                        .build(),
                TestJwtSupport.validClaims(now).build());
        hmac.sign(new MACSigner(HMAC_SECRET.getBytes(StandardCharsets.UTF_8)));

        SignedJWT confusion = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(testKeys.kid())
                        .build(),
                TestJwtSupport.validClaims(now).build());
        confusion.sign(new MACSigner(testKeys.publicJwk().toRSAPublicKey().getEncoded()));

        JWTClaimsSet missingExpiry = new JWTClaimsSet.Builder()
                .issuer(TestJwtSupport.ISSUER)
                .audience(TestJwtSupport.AUDIENCE)
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(now))
                .jwtID(UUID.randomUUID().toString())
                .build();

        String valid = TestJwtSupport.userToken(testKeys);
        int signatureStart = valid.lastIndexOf('.') + 1;
        char replacement = valid.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tampered = valid.substring(0, signatureStart)
                + replacement
                + valid.substring(signatureStart + 1);

        return List.of(
                "not-a-jwt",
                tampered,
                TestJwtSupport.signWithKeyPair(
                        otherPair, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).issuer("other-issuer").build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).audience("other-api").build()),
                new PlainJWT(TestJwtSupport.validClaims(now).build()).serialize(),
                hmac.serialize(),
                confusion.serialize(),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS512,
                        TestJwtSupport.validClaims(now).build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256, missingExpiry),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now)
                                .notBeforeTime(Date.from(now.plusSeconds(300)))
                                .build()),
                TestJwtSupport.sign(testKeys, null, JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).build()),
                TestJwtSupport.sign(testKeys, "unknown-key-id", JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).subject("not-a-uuid").build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).claim("roles", "ROLE_USER").build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).claim("roles", List.of("ROLE_OWNER")).build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).claim("roles", List.of()).build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now).claim("roles", List.of(42)).build()),
                TestJwtSupport.sign(testKeys, testKeys.kid(), JWSAlgorithm.RS256,
                        TestJwtSupport.validClaims(now)
                                .claim("roles", List.of("ROLE_USER", "ROLE_USER"))
                                .build()));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder().uri(URI.create("http://127.0.0.1:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertEnvelope(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(value -> assertThat(value).contains("no-store"));
        assertThat(response.headers().firstValue("X-Request-Id")).isPresent();
        assertThat(response.body())
                .contains("\"status\":" + status)
                .contains("\"code\":\"" + code + "\"")
                .contains("\"path\":")
                .contains("\"requestId\":")
                .doesNotContain("Exception")
                .doesNotContain("at com.recipehub")
                .doesNotContain("stackTrace");
    }
}
