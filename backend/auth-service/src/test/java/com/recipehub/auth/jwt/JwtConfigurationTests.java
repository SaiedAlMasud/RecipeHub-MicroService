package com.recipehub.auth.jwt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("integration")
class JwtConfigurationTests {

    @TempDir
    Path tempDir;

    @Test
    void createsIssuerAndVerifierFromConfiguredFiles() throws Exception {
        KeyPair keyPair = generateKeyPair();
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        writePrivatePem(privateKeyPath, keyPair.getPrivate());
        RSAKey publicKey = JwtKeyMaterial.publicJwk((RSAPublicKey) keyPair.getPublic());
        Files.writeString(jwksPath, new JWKSet(List.<JWK>of(publicKey)).toString(), StandardCharsets.UTF_8);

        try (AnnotationConfigApplicationContext context = contextWithPaths(privateKeyPath, jwksPath)) {
            assertThat(context.getBean(TokenIssuer.class)).isNotNull();
            assertThat(context.getBean(JwtDecoder.class)).isNotNull();
            assertThat(context.getBean(JwtKeyMaterial.class).currentKeyId())
                    .isEqualTo(publicKey.getKeyID());
        }
    }

    @Test
    void failsStartupWhenKeyMaterialIsMissingWithoutPrintingKeyMaterial() {
        Path missingPrivate = tempDir.resolve("missing-private.pem");
        Path missingJwks = tempDir.resolve("missing-jwks.json");

        assertThatThrownBy(() -> {
            try (AnnotationConfigApplicationContext context = contextWithPaths(missingPrivate, missingJwks)) {
                context.getBean(TokenIssuer.class);
            }
        })
                .isInstanceOf(BeanCreationException.class)
                .hasMessageContaining("JWT private key file is missing or unreadable")
                .hasMessageNotContaining("PRIVATE KEY");
    }

    @Test
    void failsStartupWhenPrivateKeyIsInvalidWithoutEchoingIt() throws Exception {
        Path privateKeyPath = tempDir.resolve("private-key.pem");
        Path jwksPath = tempDir.resolve("public-jwks.json");
        String invalidContent = "invalid key content";
        Files.writeString(privateKeyPath, invalidContent, StandardCharsets.UTF_8);
        KeyPair keyPair = generateKeyPair();
        RSAKey publicKey = JwtKeyMaterial.publicJwk((RSAPublicKey) keyPair.getPublic());
        Files.writeString(jwksPath, new JWKSet(List.<JWK>of(publicKey)).toString(), StandardCharsets.UTF_8);

        assertThatThrownBy(() -> {
            try (AnnotationConfigApplicationContext context = contextWithPaths(privateKeyPath, jwksPath)) {
                context.getBean(TokenIssuer.class);
            }
        })
                .isInstanceOf(BeanCreationException.class)
                .hasMessageContaining("Invalid JWT private key material")
                .hasMessageNotContaining(invalidContent)
                .hasMessageNotContaining("PRIVATE KEY");
    }

    private static AnnotationConfigApplicationContext contextWithPaths(Path privateKeyPath, Path jwksPath) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "auth.jwt.private-key-path", privateKeyPath.toString(),
                "auth.jwt.public-jwks-path", jwksPath.toString())));
        context.register(JwtConfiguration.class);
        context.refresh();
        return context;
    }

    private static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static void writePrivatePem(Path path, java.security.PrivateKey privateKey) throws Exception {
        String encoded = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(privateKey.getEncoded());
        String pem = "-----BEGIN " + "PRIVATE KEY-----\n"
                + encoded + "\n-----END " + "PRIVATE KEY-----\n";
        Files.writeString(path, pem, StandardCharsets.UTF_8);
    }
}
