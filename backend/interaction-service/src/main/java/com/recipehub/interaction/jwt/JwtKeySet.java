package com.recipehub.interaction.jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;

public final class JwtKeySet {

    private final Map<String, RSAKey> publicKeys;

    private JwtKeySet(Map<String, RSAKey> publicKeys) {
        this.publicKeys = Collections.unmodifiableMap(publicKeys);
    }

    public static JwtKeySet fromPublicKeys(Collection<RSAKey> keys) {
        if (keys == null || keys.isEmpty()) {
            throw new IllegalArgumentException("At least one public JWT key is required");
        }
        Map<String, RSAKey> normalized = new LinkedHashMap<>();
        for (RSAKey key : keys) {
            RSAKey publicKey = validateAndNormalizePublicKey(key);
            String kid = publicKey.getKeyID();
            if (normalized.put(kid, publicKey) != null) {
                throw new IllegalArgumentException("Duplicate JWT key id: " + kid);
            }
        }
        return new JwtKeySet(normalized);
    }

    public Optional<RSAKey> findPublicKey(String kid) {
        if (kid == null || kid.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(publicKeys.get(kid));
    }

    public Set<String> keyIds() {
        return publicKeys.keySet();
    }

    public JWKSet toPublicJwkSet() {
        return new JWKSet(new ArrayList<JWK>(publicKeys.values()));
    }

    public Map<String, Object> toPublicJwksJson() {
        return toPublicJwkSet().toJSONObject();
    }

    private static RSAKey validateAndNormalizePublicKey(RSAKey key) {
        if (key == null) {
            throw new IllegalArgumentException("JWT public key must not be null");
        }
        if (key.isPrivate()) {
            throw new IllegalArgumentException("JWT public key set must contain only public keys");
        }
        RSAKey publicKey = key.toPublicJWK();
        String kid = publicKey.getKeyID();
        if (kid == null || kid.isBlank()) {
            throw new IllegalArgumentException("JWT public key is missing a kid");
        }
        String expectedKid = thumbprint(publicKey);
        if (!expectedKid.equals(kid)) {
            throw new IllegalArgumentException("JWT public key kid does not match its RFC 7638 thumbprint");
        }
        if (publicKey.getKeyUse() != null && !KeyUse.SIGNATURE.equals(publicKey.getKeyUse())) {
            throw new IllegalArgumentException("JWT public key must be a signing key");
        }
        if (publicKey.getAlgorithm() != null && !JWSAlgorithm.RS256.equals(publicKey.getAlgorithm())) {
            throw new IllegalArgumentException("JWT public key must use RS256");
        }
        if (publicKey.size() < 2048) {
            throw new IllegalArgumentException("JWT RSA key must be at least 2048 bits");
        }
        return publicKey;
    }

    static String thumbprint(RSAKey key) {
        try {
            return key.toPublicJWK().computeThumbprint().toString();
        } catch (JOSEException exception) {
            throw new IllegalArgumentException("Unable to compute JWT key thumbprint");
        }
    }

    static List<RSAKey> publicKeys(JWKSet jwkSet) {
        List<RSAKey> keys = new ArrayList<>();
        for (JWK jwk : jwkSet.getKeys()) {
            if (!(jwk instanceof RSAKey rsaKey)) {
                throw new IllegalArgumentException("JWT public JWKS contains an unsupported key type");
            }
            if (rsaKey.isPrivate()) {
                throw new IllegalArgumentException("JWT public JWKS must contain only public keys");
            }
            keys.add(rsaKey);
        }
        return keys;
    }
}
