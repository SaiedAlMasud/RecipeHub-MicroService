package com.recipehub.auth.jwt;

import java.security.KeyPair;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.Objects;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;

public final class JwtKeyMaterial {

    private final RSAKey signingKey;
    private final JwtKeySet publicKeys;

    private JwtKeyMaterial(RSAKey signingKey, JwtKeySet publicKeys) {
        this.signingKey = signingKey;
        this.publicKeys = publicKeys;
    }

    public static JwtKeyMaterial fromKeyPair(KeyPair keyPair) {
        Objects.requireNonNull(keyPair, "keyPair");
        if (!(keyPair.getPrivate() instanceof RSAPrivateCrtKey privateKey)
                || !(keyPair.getPublic() instanceof RSAPublicKey publicKey)) {
            throw new IllegalArgumentException("JWT key pair must be RSA");
        }
        RSAKey publicJwk = publicJwk(publicKey);
        RSAKey signingKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(publicJwk.getKeyID())
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
        JwtKeySet publicKeys = JwtKeySet.fromPublicKeys(List.of(publicJwk));
        return new JwtKeyMaterial(signingKey, publicKeys);
    }

    public static JwtKeyMaterial fromSigningKeyAndPublicKeys(RSAKey signingKey, JwtKeySet publicKeys) {
        Objects.requireNonNull(signingKey, "signingKey");
        Objects.requireNonNull(publicKeys, "publicKeys");
        if (!signingKey.isPrivate()) {
            throw new IllegalArgumentException("JWT signing key must contain a private key");
        }
        String kid = signingKey.getKeyID();
        if (kid == null || kid.isBlank()) {
            throw new IllegalArgumentException("JWT signing key is missing a kid");
        }
        RSAKey derivedPublicKey = signingKey.toPublicJWK();
        if (!JwtKeySet.thumbprint(derivedPublicKey).equals(kid)) {
            throw new IllegalArgumentException("JWT signing key kid does not match its RFC 7638 thumbprint");
        }
        RSAKey publicKey = publicKeys.findPublicKey(kid)
                .orElseThrow(() -> new IllegalArgumentException(
                        "JWT signing key does not match any public key in the key set"));
        if (!publicKey.getModulus().equals(derivedPublicKey.getModulus())
                || !publicKey.getPublicExponent().equals(derivedPublicKey.getPublicExponent())) {
            throw new IllegalArgumentException(
                    "JWT signing key does not match the current public key in the key set");
        }
        return new JwtKeyMaterial(signingKey, publicKeys);
    }

    static RSAKey publicJwk(RSAPublicKey publicKey) {
        RSAKey unsigned = new RSAKey.Builder(publicKey)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
        String kid = JwtKeySet.thumbprint(unsigned);
        return new RSAKey.Builder(publicKey)
                .keyID(kid)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .build();
    }

    public RSAKey signingKey() {
        return signingKey;
    }

    public JwtKeySet publicKeys() {
        return publicKeys;
    }

    public String currentKeyId() {
        return signingKey.getKeyID();
    }
}
