package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

import com.recipehub.auth.jwt.AuthJwtProperties;
import com.recipehub.auth.jwt.JwtKeyMaterial;
import com.recipehub.auth.security.SecurityTestConfig;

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
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class, SecurityTestConfig.class})
@Tag("integration")
class JwtValidationHttpTests {

    private static final String HMAC_SECRET = "01234567890123456789012345678901";

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JwtKeyMaterial keyMaterial;

    @Autowired
    private AuthJwtProperties jwtProperties;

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
    void identityHeadersNeverSubstituteForToken() throws Exception {
        HttpResponse<String> response = send(request("/test/security/protected")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User", UUID.randomUUID().toString())
                .header("X-Roles", "ROLE_ADMIN")
                .header("X-Role", "ROLE_ADMIN")
                .header("X-Authenticated-User", UUID.randomUUID().toString())
                .header("X-Forwarded-User", UUID.randomUUID().toString())
                .GET());

        assertEnvelope(response, 401, "AUTHENTICATION_REQUIRED");
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");

        HttpResponse<String> invalidWithHeaders = send(request("/test/security/protected")
                .header("Authorization", "Bearer not-a-jwt")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-Roles", "ROLE_ADMIN")
                .GET());
        assertEnvelope(invalidWithHeaders, 401, "INVALID_TOKEN");
    }

    private List<String> invalidTokens() throws Exception {
        Instant now = Instant.now();
        KeyPair otherPair = generateKeyPair();

        SignedJWT hmac = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(keyMaterial.currentKeyId())
                        .build(),
                baseClaims(now).build());
        hmac.sign(new MACSigner(HMAC_SECRET.getBytes(StandardCharsets.UTF_8)));

        SignedJWT confusion = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(keyMaterial.currentKeyId())
                        .build(),
                baseClaims(now).build());
        confusion.sign(new MACSigner(keyMaterial.signingKey().toRSAPublicKey().getEncoded()));

        JWTClaimsSet missingExpiry = new JWTClaimsSet.Builder()
                .issuer(jwtProperties.getIssuer())
                .audience(jwtProperties.getAudience())
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(now))
                .jwtID(UUID.randomUUID().toString())
                .build();

        String valid = sign(baseClaims(now).build(), keyMaterial.currentKeyId(),
                JWSAlgorithm.RS256, keyMaterial);
        int signatureStart = valid.lastIndexOf('.') + 1;
        char replacement = valid.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tampered = valid.substring(0, signatureStart)
                + replacement
                + valid.substring(signatureStart + 1);

        return List.of(
                "not-a-jwt",
                tampered,
                signWithKeyPair(otherPair, keyMaterial.currentKeyId(), baseClaims(now).build()),
                sign(baseClaims(now).issuer("other-issuer").build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).audience("other-api").build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                new PlainJWT(baseClaims(now).build()).serialize(),
                hmac.serialize(),
                confusion.serialize(),
                sign(baseClaims(now).build(), keyMaterial.currentKeyId(),
                        JWSAlgorithm.RS512, keyMaterial),
                sign(missingExpiry, keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).notBeforeTime(Date.from(now.plusSeconds(300))).build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).build(), null, JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).build(), "unknown-key-id", JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).subject("not-a-uuid").build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).claim("roles", "ROLE_USER").build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).claim("roles", List.of("ROLE_OWNER")).build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).claim("roles", List.of()).build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).claim("roles", List.of(42)).build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial),
                sign(baseClaims(now).claim("roles", List.of("ROLE_USER", "ROLE_USER")).build(),
                        keyMaterial.currentKeyId(), JWSAlgorithm.RS256, keyMaterial));
    }

    private JWTClaimsSet.Builder baseClaims(Instant issuedAt) {
        return new JWTClaimsSet.Builder()
                .issuer(jwtProperties.getIssuer())
                .audience(jwtProperties.getAudience())
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plus(jwtProperties.getAccessTokenTtl())))
                .jwtID(UUID.randomUUID().toString());
    }

    private String sign(
            JWTClaimsSet claims,
            String kid,
            JWSAlgorithm algorithm,
            JwtKeyMaterial material) throws JOSEException {
        JWSHeader.Builder header = new JWSHeader.Builder(algorithm)
                .type(JOSEObjectType.JWT);
        if (kid != null) {
            header.keyID(kid);
        }
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner(material.signingKey()));
        return jwt.serialize();
    }

    private String signWithKeyPair(KeyPair keyPair, String kid, JWTClaimsSet claims)
            throws JOSEException {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID(kid)
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(new RSASSASigner((RSAPrivateCrtKey) keyPair.getPrivate()));
        return jwt.serialize();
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

    private static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }
}
