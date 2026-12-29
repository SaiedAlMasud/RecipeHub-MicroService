package com.recipehub.interaction;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import com.recipehub.interaction.jwt.JwtKeySet;

public final class TestJwtSupport {

    public static final String ISSUER = "recipehub-auth";
    public static final String AUDIENCE = "recipehub-api";

    private TestJwtSupport() {
    }

    public record TestKeyMaterial(KeyPair keyPair, RSAKey publicJwk, JwtKeySet publicKeys) {

        public String kid() {
            return publicJwk.getKeyID();
        }

        public RSAKey signingJwk() {
            return new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey((RSAPrivateCrtKey) keyPair.getPrivate())
                    .keyID(kid())
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .build();
        }
    }

    public static TestKeyMaterial generate() {
        KeyPair keyPair = generateKeyPair();
        RSAKey publicJwk = publicJwk((RSAPublicKey) keyPair.getPublic());
        JwtKeySet publicKeys = JwtKeySet.fromPublicKeys(List.of(publicJwk));
        return new TestKeyMaterial(keyPair, publicJwk, publicKeys);
    }

    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("RSA key generation is unavailable", exception);
        }
    }

    public static RSAKey publicJwk(RSAPublicKey publicKey) {
        RSAKey unsigned = new RSAKey.Builder(publicKey)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
        String kid;
        try {
            kid = unsigned.computeThumbprint().toString();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Unable to compute key thumbprint", exception);
        }
        return new RSAKey.Builder(publicKey)
                .keyID(kid)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
    }

    public static JWTClaimsSet.Builder validClaims(Instant issuedAt) {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject(UUID.randomUUID().toString())
                .claim("roles", List.of("ROLE_USER"))
                .issueTime(Date.from(issuedAt.truncatedTo(ChronoUnit.SECONDS)))
                .expirationTime(Date.from(issuedAt.plusSeconds(900).truncatedTo(ChronoUnit.SECONDS)))
                .jwtID(UUID.randomUUID().toString());
    }

    public static String userToken(TestKeyMaterial material) {
        return userToken(material, UUID.randomUUID());
    }

    public static String userToken(TestKeyMaterial material, UUID subject) {
        JWTClaimsSet claims = validClaims(Instant.now())
                .subject(subject.toString())
                .build();
        return sign(material, material.kid(), JWSAlgorithm.RS256, claims);
    }

    public static String adminToken(TestKeyMaterial material) {
        JWTClaimsSet claims = validClaims(Instant.now())
                .claim("roles", List.of("ROLE_ADMIN"))
                .build();
        return sign(material, material.kid(), JWSAlgorithm.RS256, claims);
    }

    public static String expiredToken(TestKeyMaterial material) {
        Instant issuedAt = Instant.now().minusSeconds(3600);
        JWTClaimsSet claims = validClaims(issuedAt)
                .expirationTime(Date.from(issuedAt.plusSeconds(60)))
                .build();
        return sign(material, material.kid(), JWSAlgorithm.RS256, claims);
    }

    public static String sign(
            TestKeyMaterial material,
            String kid,
            JWSAlgorithm algorithm,
            JWTClaimsSet claims) {
        JWSHeader.Builder header = new JWSHeader.Builder(algorithm)
                .type(JOSEObjectType.JWT);
        if (kid != null) {
            header.keyID(kid);
        }
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        try {
            jwt.sign(new RSASSASigner(material.signingJwk()));
        } catch (JOSEException exception) {
            throw new IllegalStateException("Unable to sign test token", exception);
        }
        return jwt.serialize();
    }

    public static String signWithKeyPair(
            KeyPair keyPair,
            String kid,
            JWSAlgorithm algorithm,
            JWTClaimsSet claims) {
        JWSHeader.Builder header = new JWSHeader.Builder(algorithm)
                .type(JOSEObjectType.JWT);
        if (kid != null) {
            header.keyID(kid);
        }
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        try {
            jwt.sign(new RSASSASigner((RSAPrivateCrtKey) keyPair.getPrivate()));
        } catch (JOSEException exception) {
            throw new IllegalStateException("Unable to sign test token", exception);
        }
        return jwt.serialize();
    }
}
