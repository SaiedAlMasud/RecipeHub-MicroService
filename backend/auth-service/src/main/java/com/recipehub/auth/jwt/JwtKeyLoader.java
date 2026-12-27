package com.recipehub.auth.jwt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.text.ParseException;
import java.util.Base64;
import java.util.List;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;

public final class JwtKeyLoader {

    private static final String PRIVATE_KEY_BEGIN = "-----BEGIN " + "PRIVATE KEY-----";
    private static final String PRIVATE_KEY_END = "-----END " + "PRIVATE KEY-----";

    private JwtKeyLoader() {
    }

    public static JwtKeySet loadPublicKeys(Path publicJwksPath) {
        if (publicJwksPath == null) {
            throw new IllegalStateException("JWT public JWKS path is not configured");
        }
        if (!Files.isRegularFile(publicJwksPath)) {
            throw new IllegalStateException(
                    "JWT public JWKS file is missing or unreadable: " + publicJwksPath);
        }
        String content;
        try {
            content = Files.readString(publicJwksPath, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "JWT public JWKS file is missing or unreadable: " + publicJwksPath);
        }
        JWKSet jwkSet;
        try {
            jwkSet = JWKSet.parse(content);
        } catch (ParseException exception) {
            throw new IllegalStateException(
                    "Invalid JWT public JWKS material: " + publicJwksPath);
        }
        if (jwkSet.containsNonPublicKeys()) {
            throw new IllegalStateException(
                    "JWT public JWKS must contain only public keys: " + publicJwksPath);
        }
        try {
            List<RSAKey> keys = JwtKeySet.publicKeys(jwkSet);
            return JwtKeySet.fromPublicKeys(keys);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Invalid JWT public JWKS material (" + exception.getMessage() + "): " + publicJwksPath);
        }
    }

    public static JwtKeyMaterial loadSigningMaterial(Path privateKeyPath, Path publicJwksPath) {
        RSAPrivateCrtKey privateKey = loadPrivateKey(privateKeyPath);
        JwtKeySet publicKeys = loadPublicKeys(publicJwksPath);
        RSAPublicKey publicKey;
        try {
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            publicKey = (RSAPublicKey) keyFactory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
        } catch (GeneralSecurityException exception) {
            throw invalidPrivateKey(privateKeyPath);
        }
        RSAKey publicJwk = JwtKeyMaterial.publicJwk(publicKey);
        String kid = publicJwk.getKeyID();
        if (publicKeys.findPublicKey(kid).isEmpty()) {
            throw new IllegalStateException(
                    "JWT private key does not match the current public key in the JWKS: " + privateKeyPath);
        }
        RSAKey signingKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(kid)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
        try {
            return JwtKeyMaterial.fromSigningKeyAndPublicKeys(signingKey, publicKeys);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "JWT private key does not match the current public key in the JWKS: " + privateKeyPath);
        }
    }

    private static RSAPrivateCrtKey loadPrivateKey(Path privateKeyPath) {
        if (privateKeyPath == null) {
            throw new IllegalStateException("JWT private key path is not configured");
        }
        if (!Files.isRegularFile(privateKeyPath)) {
            throw new IllegalStateException(
                    "JWT private key file is missing or unreadable: " + privateKeyPath);
        }
        String pem;
        try {
            pem = Files.readString(privateKeyPath, StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "JWT private key file is missing or unreadable: " + privateKeyPath);
        }
        if (!pem.startsWith(PRIVATE_KEY_BEGIN) || !pem.endsWith(PRIVATE_KEY_END)) {
            throw invalidPrivateKey(privateKeyPath);
        }
        String encoded = pem.substring(PRIVATE_KEY_BEGIN.length(), pem.length() - PRIVATE_KEY_END.length())
                .replaceAll("\\s", "");
        if (encoded.isEmpty()) {
            throw invalidPrivateKey(privateKeyPath);
        }
        try {
            byte[] der = Base64.getDecoder().decode(encoded);
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
            if (!(privateKey instanceof RSAPrivateCrtKey rsaPrivateKey)
                    || rsaPrivateKey.getModulus().bitLength() < 2048) {
                throw invalidPrivateKey(privateKeyPath);
            }
            return rsaPrivateKey;
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw invalidPrivateKey(privateKeyPath);
        }
    }

    private static IllegalStateException invalidPrivateKey(Path path) {
        return new IllegalStateException(
                "Invalid JWT private key material: expected a PKCS#8 RSA key of at least 2048 bits ("
                        + path + ")");
    }
}
