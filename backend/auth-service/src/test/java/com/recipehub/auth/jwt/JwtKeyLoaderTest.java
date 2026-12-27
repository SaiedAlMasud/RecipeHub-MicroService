package com.recipehub.auth.jwt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.List;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtKeyLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsSigningMaterialMatchingPublicJwks() throws Exception {
        KeyPair keyPair = generateKeyPair();
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writePrivatePem(privateKeyPath, keyPair.getPrivate());
        writeJwks(jwksPath, publicJwk(keyPair));

        JwtKeyMaterial material = JwtKeyLoader.loadSigningMaterial(privateKeyPath, jwksPath);

        assertThat(material.signingKey().isPrivate()).isTrue();
        assertThat(material.currentKeyId()).isEqualTo(JwtKeySet.thumbprint(material.signingKey()));
        assertThat(material.publicKeys().keyIds()).containsExactly(material.currentKeyId());
        assertThat(material.publicKeys().toPublicJwkSet().containsNonPublicKeys()).isFalse();
    }

    @Test
    void loadsPublicKeysOnly() throws Exception {
        KeyPair keyPair = generateKeyPair();
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writeJwks(jwksPath, publicJwk(keyPair));

        JwtKeySet keySet = JwtKeyLoader.loadPublicKeys(jwksPath);

        assertThat(keySet.keyIds()).hasSize(1);
        assertThat(keySet.toPublicJwkSet().containsNonPublicKeys()).isFalse();
    }

    @Test
    void failsWhenPrivateKeyFileIsMissing() {
        Path missingPrivate = tempDir.resolve("missing-private.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");

        assertThatThrownBy(() -> JwtKeyLoader.loadSigningMaterial(missingPrivate, jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT private key file is missing or unreadable")
                .hasMessageNotContaining("PRIVATE KEY");
    }

    @Test
    void failsWhenPublicJwksFileIsMissing() throws Exception {
        KeyPair keyPair = generateKeyPair();
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path missingJwks = tempDir.resolve("missing-jwks.json");
        writePrivatePem(privateKeyPath, keyPair.getPrivate());

        assertThatThrownBy(() -> JwtKeyLoader.loadSigningMaterial(privateKeyPath, missingJwks))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT public JWKS file is missing or unreadable");
    }

    @Test
    void failsWhenPrivateKeyMaterialIsInvalidWithoutEchoingIt() throws Exception {
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writeJwks(jwksPath, publicJwk(generateKeyPair()));
        String invalidContent = "not a private key fixture";
        Files.writeString(privateKeyPath, invalidContent, StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadSigningMaterial(privateKeyPath, jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT private key material")
                .hasMessageNotContaining(invalidContent)
                .hasMessageNotContaining("PRIVATE KEY");
    }

    @Test
    void failsWhenPublicJwksMaterialIsInvalid() throws Exception {
        KeyPair keyPair = generateKeyPair();
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writePrivatePem(privateKeyPath, keyPair.getPrivate());
        Files.writeString(jwksPath, "{not-json", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadSigningMaterial(privateKeyPath, jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT public JWKS material")
                .hasMessageNotContaining("{not-json");
    }

    @Test
    void failsWhenPrivateKeyDoesNotMatchPublicJwks() throws Exception {
        KeyPair privatePair = generateKeyPair();
        KeyPair publicPair = generateKeyPair();
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writePrivatePem(privateKeyPath, privatePair.getPrivate());
        writeJwks(jwksPath, publicJwk(publicPair));

        assertThatThrownBy(() -> JwtKeyLoader.loadSigningMaterial(privateKeyPath, jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does not match the current public key");
    }

    @Test
    void failsWhenPublicJwksContainsPrivateKeyMaterial() throws Exception {
        KeyPair keyPair = generateKeyPair();
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writePrivatePem(privateKeyPath, keyPair.getPrivate());
        RSAKey privateJwk = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey((RSAPrivateKey) keyPair.getPrivate())
                .keyID(JwtKeySet.thumbprint(publicJwk(keyPair)))
                .build();
        Files.writeString(jwksPath, new JWKSet(List.<JWK>of(privateJwk)).toString(false), StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must contain only public keys");
    }

    @Test
    void failsWhenPublicKeyKidDoesNotMatchThumbprint() throws Exception {
        KeyPair keyPair = generateKeyPair();
        RSAKey validPublicKey = publicJwk(keyPair);
        RSAKey wrongKid = new RSAKey.Builder(validPublicKey).keyID("not-the-thumbprint").build();
        JwtKeySet keySet = JwtKeySet.fromPublicKeys(List.of(publicJwk(generateKeyPair())));
        assertThat(keySet.keyIds()).hasSize(1);

        assertThatThrownBy(() -> JwtKeySet.fromPublicKeys(List.of(wrongKid)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("kid does not match");
    }

    private static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static RSAKey publicJwk(KeyPair keyPair) {
        return JwtKeyMaterial.publicJwk((RSAPublicKey) keyPair.getPublic());
    }

    private static void writePrivatePem(Path path, java.security.PrivateKey privateKey) throws Exception {
        String encoded = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(privateKey.getEncoded());
        String pem = "-----BEGIN " + "PRIVATE KEY-----\n"
                + encoded + "\n-----END " + "PRIVATE KEY-----\n";
        Files.writeString(path, pem, StandardCharsets.UTF_8);
    }

    private static void writeJwks(Path path, RSAKey... keys) throws Exception {
        Files.writeString(path, new JWKSet(List.<JWK>of(keys)).toString(), StandardCharsets.UTF_8);
    }
}
