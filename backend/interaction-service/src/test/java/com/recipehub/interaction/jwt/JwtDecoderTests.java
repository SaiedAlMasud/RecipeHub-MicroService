package com.recipehub.interaction.jwt;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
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

import com.recipehub.interaction.TestJwtSupport;
import com.recipehub.interaction.security.TokenFailureClassifier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class JwtDecoderTests {

    private static final Instant BASE = Instant.parse("2026-12-27T12:00:00Z");
    private static final Clock BASE_CLOCK = Clock.fixed(BASE, ZoneOffset.UTC);

    private JwtProperties properties;
    private TestJwtSupport.TestKeyMaterial material;

    @BeforeEach
    void setUp() {
        properties = new JwtProperties();
        properties.setIssuer(TestJwtSupport.ISSUER);
        properties.setAudience(TestJwtSupport.AUDIENCE);
        properties.setClockSkew(Duration.ofSeconds(60));
        material = TestJwtSupport.generate();
    }

    @Test
    void verifiesValidAccessToken() {
        JWTClaimsSet claims = TestJwtSupport.validClaims(BASE).build();
        String token = TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256, claims);

        Jwt verified = decoder(material.publicKeys(), BASE_CLOCK).decode(token);

        assertThat(verified.getSubject()).isEqualTo(claims.getSubject());
        assertThat(verified.getClaimAsStringList("roles")).containsExactly("ROLE_USER");
    }

    @Test
    void allowsExpiryAndNotBeforeWithinSkewBoundary() {
        String token = TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).build());
        Instant expiresAt = BASE.plusSeconds(900);

        assertThat(decoder(material.publicKeys(),
                Clock.fixed(expiresAt.plusSeconds(60), ZoneOffset.UTC)).decode(token).getSubject())
                .isNotBlank();

        String notBeforeBoundary = TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE)
                        .notBeforeTime(Date.from(BASE.plusSeconds(60)))
                        .build());
        assertThat(decoder(material.publicKeys(), BASE_CLOCK).decode(notBeforeBoundary).getSubject())
                .isNotBlank();
    }

    @Test
    void rejectsExpiredAndFutureNotBeforeOutsideSkew() {
        String token = TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).build());
        Instant expiresAt = BASE.plusSeconds(900);
        Throwable expired = catchThrowable(() -> decoder(material.publicKeys(),
                Clock.fixed(expiresAt.plusSeconds(61), ZoneOffset.UTC)).decode(token));
        assertThat(expired).isInstanceOf(JwtValidationException.class);
        assertThat(TokenFailureClassifier.classify(expired))
                .isEqualTo(TokenFailureClassifier.Reason.TOKEN_EXPIRED);

        String future = TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE)
                        .notBeforeTime(Date.from(BASE.plusSeconds(61)))
                        .build());
        assertInvalid(future, material, BASE_CLOCK);
    }

    @Test
    void rejectsWrongSigningKeyAndAlgorithmConfusion() {
        KeyPair otherPair = TestJwtSupport.generateKeyPair();
        String wrongKey = TestJwtSupport.signWithKeyPair(otherPair, material.kid(),
                JWSAlgorithm.RS256, TestJwtSupport.validClaims(BASE).build());
        assertInvalid(wrongKey, material, BASE_CLOCK);

        assertInvalid(new PlainJWT(TestJwtSupport.validClaims(BASE).build()).serialize(),
                material, BASE_CLOCK);

        SignedJWT hmac = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(material.kid())
                        .build(),
                TestJwtSupport.validClaims(BASE).build());
        try {
            hmac.sign(new MACSigner("01234567890123456789012345678901"
                    .getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
        assertInvalid(hmac.serialize(), material, BASE_CLOCK);

        SignedJWT confusion = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(material.kid())
                        .build(),
                TestJwtSupport.validClaims(BASE).build());
        try {
            confusion.sign(new MACSigner(material.publicJwk().toRSAPublicKey().getEncoded()));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
        assertInvalid(confusion.serialize(), material, BASE_CLOCK);

        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS512,
                TestJwtSupport.validClaims(BASE).build()), material, BASE_CLOCK);
    }

    @Test
    void rejectsWrongIssuerAudienceExpiryKeyIdSubjectAndRoles() {
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).issuer("other-issuer").build()), material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).audience("other-api").build()), material, BASE_CLOCK);

        JWTClaimsSet missingExpiry = new JWTClaimsSet.Builder()
                .issuer(TestJwtSupport.ISSUER)
                .audience(TestJwtSupport.AUDIENCE)
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(BASE))
                .jwtID(UUID.randomUUID().toString())
                .build();
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256, missingExpiry),
                material, BASE_CLOCK);

        assertInvalid(TestJwtSupport.sign(material, null, JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).build()), material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, "unknown-key-id", JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).build()), material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).subject("not-a-uuid").build()), material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).claim("roles", "ROLE_USER").build()),
                material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).claim("roles", List.of("ROLE_OWNER")).build()),
                material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).claim("roles", List.of()).build()),
                material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).claim("roles", List.of(42)).build()),
                material, BASE_CLOCK);
        assertInvalid(TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE)
                        .claim("roles", List.of("ROLE_USER", "ROLE_USER")).build()),
                material, BASE_CLOCK);
    }

    @Test
    void verifiesOldAndNewPublicKeysDuringRotation() {
        TestJwtSupport.TestKeyMaterial oldMaterial = TestJwtSupport.generate();
        JwtKeySet rotated = JwtKeySet.fromPublicKeys(List.of(oldMaterial.publicJwk(), material.publicJwk()));

        String oldToken = TestJwtSupport.sign(oldMaterial, oldMaterial.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).build());
        String newToken = TestJwtSupport.sign(material, material.kid(), JWSAlgorithm.RS256,
                TestJwtSupport.validClaims(BASE).build());

        assertThat(decoder(rotated, BASE_CLOCK).decode(oldToken).getSubject()).isNotBlank();
        assertThat(decoder(rotated, BASE_CLOCK).decode(newToken).getSubject()).isNotBlank();
        assertInvalid(oldToken, material, BASE_CLOCK);
    }

    private void assertInvalid(
            String token,
            TestJwtSupport.TestKeyMaterial keyMaterial,
            Clock clock) {
        Throwable failure = catchThrowable(() -> decoder(keyMaterial.publicKeys(), clock).decode(token));
        assertThat(failure).isInstanceOf(JwtException.class);
        assertThat(TokenFailureClassifier.classify(failure))
                .isEqualTo(TokenFailureClassifier.Reason.INVALID_TOKEN);
    }

    private JwtDecoder decoder(JwtKeySet publicKeys, Clock clock) {
        return JwtDecoderFactory.create(properties, publicKeys, clock);
    }
}
