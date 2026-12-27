package com.recipehub.auth.jwt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

import com.recipehub.auth.security.TokenFailureClassifier;
import com.recipehub.auth.security.TokenFailureClassifier.Reason;
import com.recipehub.auth.user.Role;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class JwtTokenTest {

    private static final Instant BASE = Instant.parse("2026-12-27T12:00:00Z");
    private static final UUID USER_ID = UUID.fromString("2f1c8a0e-7d5b-4b41-9a7b-3a0f3a2c1d4e");
    private static final Clock BASE_CLOCK = Clock.fixed(BASE, ZoneOffset.UTC);

    private static AuthJwtProperties properties;
    private static JwtKeyMaterial keyMaterial;

    @TempDir
    Path tempDir;

    @BeforeAll
    static void createKeys() throws Exception {
        properties = new AuthJwtProperties();
        properties.setIssuer("recipehub-auth");
        properties.setAudience("recipehub-api");
        keyMaterial = generateMaterial();
    }

    @Test
    void issuesAndVerifiesValidAccessToken() throws Exception {
        String token = new TokenIssuer(properties, keyMaterial, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_USER));

        SignedJWT parsed = SignedJWT.parse(token);
        assertThat(parsed.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(parsed.getHeader().getType()).isEqualTo(JOSEObjectType.JWT);
        assertThat(parsed.getHeader().getKeyID()).isEqualTo(keyMaterial.currentKeyId());

        JWTClaimsSet claims = parsed.getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(claims.getIssuer()).isEqualTo("recipehub-auth");
        assertThat(claims.getAudience()).containsExactly("recipehub-api");
        assertThat(claims.getClaim("roles")).isEqualTo(List.of("ROLE_USER"));
        assertThat(claims.getIssueTime()).isEqualTo(Date.from(BASE));
        assertThat(claims.getExpirationTime())
                .isEqualTo(Date.from(BASE.plus(properties.getAccessTokenTtl())));
        assertThat(UUID.fromString(claims.getJWTID())).isNotNull();
        assertThat(claims.getClaims().keySet())
                .containsExactlyInAnyOrder("sub", "roles", "iss", "aud", "iat", "exp", "jti");

        Jwt verified = decoder(keyMaterial, BASE_CLOCK).decode(token);
        assertThat(verified.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(verified.getClaimAsStringList("roles")).containsExactly("ROLE_USER");
        assertThat(verified.getExpiresAt()).isEqualTo(BASE.plus(properties.getAccessTokenTtl()));
    }

    @Test
    void issuesAllKnownRoles() {
        String token = new TokenIssuer(properties, keyMaterial, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_ADMIN, Role.ROLE_USER));

        Jwt verified = decoder(keyMaterial, BASE_CLOCK).decode(token);
        assertThat(verified.getClaimAsStringList("roles"))
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
    }

    @Test
    void rejectsTokenSignedByAnotherKey() throws Exception {
        JwtKeyMaterial otherMaterial = generateMaterial();
        String token = new TokenIssuer(properties, otherMaterial, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_USER));

        assertInvalid(token, keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsNoneAlgorithmToken() throws Exception {
        String token = new PlainJWT(validClaims(BASE).build()).serialize();

        assertInvalid(token, keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsHmacSignedToken() throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(JOSEObjectType.JWT)
                .keyID(keyMaterial.currentKeyId())
                .build();
        SignedJWT jwt = new SignedJWT(header, validClaims(BASE).build());
        jwt.sign(new MACSigner("01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8)));

        assertInvalid(jwt.serialize(), keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsAlgorithmConfusionWithRsaPublicKeyAsHmacSecret() throws Exception {
        byte[] publicKeyBytes = keyMaterial.signingKey().toRSAPublicKey().getEncoded();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(JOSEObjectType.JWT)
                .keyID(keyMaterial.currentKeyId())
                .build();
        SignedJWT jwt = new SignedJWT(header, validClaims(BASE).build());
        jwt.sign(new MACSigner(publicKeyBytes));

        assertInvalid(jwt.serialize(), keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsRsaAlgorithmOtherThanRs256() throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS512)
                .type(JOSEObjectType.JWT)
                .keyID(keyMaterial.currentKeyId())
                .build();
        SignedJWT jwt = new SignedJWT(header, validClaims(BASE).build());
        jwt.sign(new RSASSASigner(keyMaterial.signingKey()));

        assertInvalid(jwt.serialize(), keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        String token = sign(validClaims(BASE).issuer("other-issuer").build(), keyMaterial);

        assertInvalid(token, keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsWrongAudience() throws Exception {
        String token = sign(validClaims(BASE).audience("other-api").build(), keyMaterial);

        assertInvalid(token, keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsMissingExpiry() throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.getIssuer())
                .audience(properties.getAudience())
                .subject(USER_ID.toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(BASE))
                .jwtID(UUID.randomUUID().toString())
                .build();
        String token = sign(claims, keyMaterial);

        assertInvalid(token, keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsExpiredTokenOutsideSkew() {
        String token = new TokenIssuer(properties, keyMaterial, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_USER));
        Instant expiresAt = BASE.plus(properties.getAccessTokenTtl());

        Throwable failure = catchThrowable(() -> decoder(
                keyMaterial, Clock.fixed(expiresAt.plusSeconds(61), ZoneOffset.UTC)).decode(token));

        assertThat(failure).isInstanceOf(JwtValidationException.class);
        assertThat(TokenFailureClassifier.classify(failure)).isEqualTo(Reason.TOKEN_EXPIRED);
    }

    @Test
    void allowsExpiryWithinClockSkewBoundary() {
        String token = new TokenIssuer(properties, keyMaterial, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_USER));
        Instant expiresAt = BASE.plus(properties.getAccessTokenTtl());

        Jwt verified = decoder(keyMaterial, Clock.fixed(expiresAt.plusSeconds(60), ZoneOffset.UTC))
                .decode(token);
        assertThat(verified.getSubject()).isEqualTo(USER_ID.toString());
    }

    @Test
    void rejectsFutureNotBeforeOutsideSkew() throws Exception {
        String token = sign(validClaims(BASE)
                .notBeforeTime(Date.from(BASE.plusSeconds(61)))
                .build(), keyMaterial);

        assertInvalid(token, keyMaterial, BASE_CLOCK);
    }

    @Test
    void allowsNotBeforeWithinClockSkewBoundary() throws Exception {
        String token = sign(validClaims(BASE)
                .notBeforeTime(Date.from(BASE.plusSeconds(60)))
                .build(), keyMaterial);

        Jwt verified = decoder(keyMaterial, BASE_CLOCK).decode(token);
        assertThat(verified.getSubject()).isEqualTo(USER_ID.toString());
    }

    @Test
    void rejectsTokenWithoutKeyId() throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .build();
        SignedJWT jwt = new SignedJWT(header, validClaims(BASE).build());
        jwt.sign(new RSASSASigner(keyMaterial.signingKey()));

        assertInvalid(jwt.serialize(), keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsUnknownKeyId() throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID("unknown-key-id")
                .build();
        SignedJWT jwt = new SignedJWT(header, validClaims(BASE).build());
        jwt.sign(new RSASSASigner(keyMaterial.signingKey()));

        assertInvalid(jwt.serialize(), keyMaterial, BASE_CLOCK);
    }

    @Test
    void rejectsInvalidSubjectUuid() throws Exception {
        for (String subject : List.of("not-a-uuid", "1-1-1-1-1", "")) {
            String token = sign(validClaims(BASE).subject(subject).build(), keyMaterial);
            assertInvalid(token, keyMaterial, BASE_CLOCK);
        }
    }

    @Test
    void rejectsMalformedOrUnknownRoles() throws Exception {
        List<Object> invalidRoles = List.of(
                "ROLE_USER",
                List.of("ROLE_OWNER"),
                List.of(42),
                List.of(),
                List.of("ROLE_USER", 42));
        for (Object roles : invalidRoles) {
            String token = sign(validClaims(BASE).claim("roles", roles).build(), keyMaterial);
            assertInvalid(token, keyMaterial, BASE_CLOCK);
        }
    }

    @Test
    void verifiesOldAndNewPublicKeysDuringRotationUntilOldKeyIsRemoved() throws Exception {
        KeyPair oldPair = generateKeyPair();
        KeyPair newPair = generateKeyPair();
        JwtKeyMaterial oldMaterial = JwtKeyMaterial.fromKeyPair(oldPair);
        JwtKeyMaterial newMaterial = JwtKeyMaterial.fromKeyPair(newPair);
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writePrivatePem(privateKeyPath, newPair);
        writePublicJwks(jwksPath, oldMaterial, newMaterial);

        JwtKeyMaterial loaded = JwtKeyLoader.loadSigningMaterial(privateKeyPath, jwksPath);
        assertThat(loaded.currentKeyId()).isEqualTo(newMaterial.currentKeyId());

        String newToken = new TokenIssuer(properties, loaded, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_USER));
        String oldToken = new TokenIssuer(properties, oldMaterial, BASE_CLOCK)
                .issue(USER_ID, List.of(Role.ROLE_USER));
        JwtDecoder verifier = decoder(loaded.publicKeys(), BASE_CLOCK);
        assertThat(verifier.decode(newToken).getSubject()).isEqualTo(USER_ID.toString());
        assertThat(verifier.decode(oldToken).getSubject()).isEqualTo(USER_ID.toString());

        writePublicJwks(jwksPath, newMaterial);
        JwtKeyMaterial afterRemoval = JwtKeyLoader.loadSigningMaterial(privateKeyPath, jwksPath);
        JwtDecoder afterRemovalVerifier = decoder(afterRemoval.publicKeys(), BASE_CLOCK);
        assertThat(afterRemovalVerifier.decode(newToken).getSubject()).isEqualTo(USER_ID.toString());
        Throwable failure = catchThrowable(() -> afterRemovalVerifier.decode(oldToken));
        assertThat(failure).isInstanceOf(JwtException.class);
        assertThat(TokenFailureClassifier.classify(failure)).isEqualTo(Reason.INVALID_TOKEN);
    }

    private static JWTClaimsSet.Builder validClaims(Instant issuedAt) {
        return new JWTClaimsSet.Builder()
                .issuer(properties.getIssuer())
                .audience(properties.getAudience())
                .subject(USER_ID.toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plus(properties.getAccessTokenTtl())))
                .jwtID(UUID.randomUUID().toString());
    }

    private static String sign(JWTClaimsSet claims, JwtKeyMaterial material) throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID(material.currentKeyId())
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(new RSASSASigner(material.signingKey()));
        return jwt.serialize();
    }

    private static void assertInvalid(String token, JwtKeyMaterial material, Clock clock) {
        JwtDecoder decoder = decoder(material, clock);
        Throwable failure = catchThrowable(() -> decoder.decode(token));
        assertThat(failure).isInstanceOf(JwtException.class);
        assertThat(TokenFailureClassifier.classify(failure)).isEqualTo(Reason.INVALID_TOKEN);
    }

    private static JwtDecoder decoder(JwtKeyMaterial material, Clock clock) {
        return decoder(material.publicKeys(), clock);
    }

    private static JwtDecoder decoder(JwtKeySet publicKeys, Clock clock) {
        return JwtDecoderFactory.create(properties, publicKeys, clock);
    }

    private static JwtKeyMaterial generateMaterial() throws Exception {
        return JwtKeyMaterial.fromKeyPair(generateKeyPair());
    }

    private static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static void writePrivatePem(Path path, KeyPair keyPair) throws Exception {
        String encoded = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(keyPair.getPrivate().getEncoded());
        String pem = "-----BEGIN " + "PRIVATE KEY-----\n"
                + encoded + "\n-----END " + "PRIVATE KEY-----\n";
        Files.writeString(path, pem, StandardCharsets.UTF_8);
    }

    private static void writePublicJwks(Path path, JwtKeyMaterial... materials) throws Exception {
        List<JWK> keys = List.of(materials).stream()
                .map(material -> material.signingKey().toPublicJWK())
                .map(jwk -> (JWK) jwk)
                .toList();
        Files.writeString(path, new JWKSet(keys).toString(), StandardCharsets.UTF_8);
    }
}
