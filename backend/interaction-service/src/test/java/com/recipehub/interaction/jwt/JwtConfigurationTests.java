package com.recipehub.interaction.jwt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;

import com.recipehub.interaction.TestJwtSupport;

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
    void createsVerifierFromConfiguredPublicJwksFile() throws Exception {
        TestJwtSupport.TestKeyMaterial material = TestJwtSupport.generate();
        Path jwksPath = tempDir.resolve("public-jwks.json");
        Files.writeString(jwksPath, new JWKSet(List.<JWK>of(material.publicJwk())).toString(),
                StandardCharsets.UTF_8);

        try (AnnotationConfigApplicationContext context = contextWithPath(jwksPath)) {
            assertThat(context.getBean(JwtDecoder.class)).isNotNull();
            assertThat(context.getBean(JwtKeySet.class).keyIds()).containsExactly(material.kid());
        }
    }

    @Test
    void failsStartupWhenNoUsablePublicKeyExists() {
        Path missingJwks = tempDir.resolve("missing-jwks.json");

        assertThatThrownBy(() -> {
            try (AnnotationConfigApplicationContext context = contextWithPath(missingJwks)) {
                context.getBean(JwtDecoder.class);
            }
        })
                .isInstanceOf(BeanCreationException.class)
                .hasMessageContaining("JWT public JWKS file is missing or unreadable");
    }

    private static AnnotationConfigApplicationContext contextWithPath(Path jwksPath) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "interaction.jwt.public-jwks-path", jwksPath.toString())));
        context.register(JwtConfiguration.class);
        context.refresh();
        return context;
    }
}
