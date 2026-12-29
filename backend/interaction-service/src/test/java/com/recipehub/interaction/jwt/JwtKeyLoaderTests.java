package com.recipehub.interaction.jwt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.List;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

import com.recipehub.interaction.TestJwtSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtKeyLoaderTests {

    @TempDir
    Path tempDir;

    @Test
    void loadsPublicKeysOnly() throws Exception {
        TestJwtSupport.TestKeyMaterial material = TestJwtSupport.generate();
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writeJwks(jwksPath, material.publicJwk());

        JwtKeySet keySet = JwtKeyLoader.loadPublicKeys(jwksPath);

        assertThat(keySet.keyIds()).containsExactly(material.kid());
        assertThat(keySet.toPublicJwkSet().containsNonPublicKeys()).isFalse();
    }

    @Test
    void failsWhenPublicJwksFileIsMissing() {
        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(tempDir.resolve("missing.json")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT public JWKS file is missing or unreadable");
    }

    @Test
    void failsWhenPublicJwksMaterialIsInvalidWithoutEchoingContent() throws Exception {
        Path jwksPath = tempDir.resolve("public-jwks.json");
        String invalid = "{not-json";
        Files.writeString(jwksPath, invalid, StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT public JWKS material")
                .hasMessageNotContaining(invalid);
    }

    @Test
    void failsWhenPublicJwksContainsPrivateKeyMaterial() throws Exception {
        KeyPair pair = TestJwtSupport.generateKeyPair();
        String kid = TestJwtSupport.publicJwk((RSAPublicKey) pair.getPublic()).getKeyID();
        RSAKey privateJwk = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateCrtKey) pair.getPrivate())
                .keyID(kid)
                .build();
        Path jwksPath = tempDir.resolve("private-jwks.json");
        Files.writeString(jwksPath, new JWKSet(List.<JWK>of(privateJwk)).toString(false),
                StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must contain only public keys");
    }

    @Test
    void failsWhenPublicJwksIsEmpty() throws Exception {
        Path jwksPath = tempDir.resolve("empty-jwks.json");
        Files.writeString(jwksPath, "{\"keys\":[]}", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT public JWKS material");
    }

    @Test
    void failsWhenPublicKeyKidDoesNotMatchThumbprint() throws Exception {
        TestJwtSupport.TestKeyMaterial material = TestJwtSupport.generate();
        RSAKey wrongKid = new RSAKey.Builder(material.publicJwk()).keyID("not-the-thumbprint").build();
        Path jwksPath = tempDir.resolve("wrong-kid.json");
        writeJwks(jwksPath, wrongKid);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT public JWKS material");
    }

    @Test
    void failsWhenPublicKeyAlgorithmIsNotRs256() throws Exception {
        TestJwtSupport.TestKeyMaterial material = TestJwtSupport.generate();
        RSAKey wrongAlgorithm = new RSAKey.Builder(material.publicJwk())
                .algorithm(com.nimbusds.jose.JWSAlgorithm.RS512)
                .build();
        Path jwksPath = tempDir.resolve("wrong-alg.json");
        writeJwks(jwksPath, wrongAlgorithm);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(jwksPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT public JWKS material");
    }

    @Test
    void failsWhenPrivateKeyPemIsSuppliedInsteadOfPublicJwks() throws Exception {
        TestJwtSupport.TestKeyMaterial material = TestJwtSupport.generate();
        String encoded = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(material.keyPair().getPrivate().getEncoded());
        String pem = "-----BEGIN " + "PRIVATE KEY-----\n"
                + encoded + "\n-----END " + "PRIVATE KEY-----\n";
        Path pemPath = tempDir.resolve("private-key.pem");
        Files.writeString(pemPath, pem, StandardCharsets.UTF_8);

        assertThatThrownBy(() -> JwtKeyLoader.loadPublicKeys(pemPath))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid JWT public JWKS material")
                .hasMessageNotContaining("PRIVATE KEY");
    }

    private static void writeJwks(Path path, RSAKey... keys) throws Exception {
        Files.writeString(path, new JWKSet(List.<JWK>of(keys)).toString(), StandardCharsets.UTF_8);
    }
}
