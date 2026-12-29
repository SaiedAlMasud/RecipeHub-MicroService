package com.recipehub.interaction.jwt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.util.List;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

public final class JwtKeyLoader {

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
}
