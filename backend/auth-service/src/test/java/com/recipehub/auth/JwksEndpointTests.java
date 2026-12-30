package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.recipehub.auth.jwt.JwtKeyMaterial;
import com.recipehub.auth.jwt.TokenIssuer;
import com.recipehub.auth.user.Role;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@Tag("integration")
class JwksEndpointTests {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JwtKeyMaterial keyMaterial;

    @Autowired
    private TokenIssuer tokenIssuer;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Test
    void jwksEndpointExposesOnlyPublicCurrentKey() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/.well-known/jwks.json"))
                .GET()
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(value -> assertThat(value).contains("application/json"));

        JWKSet jwkSet = JWKSet.parse(response.body());
        assertThat(jwkSet.getKeys()).hasSize(1);
        assertThat(jwkSet.containsNonPublicKeys()).isFalse();
        assertThat(response.body())
                .doesNotContain("\"d\"")
                .doesNotContain("\"p\"")
                .doesNotContain("\"q\"")
                .doesNotContain("\"dp\"")
                .doesNotContain("\"dq\"")
                .doesNotContain("\"qi\"");
        var jwk = jwkSet.getKeys().getFirst();
        assertThat(jwk).isInstanceOf(RSAKey.class);
        RSAKey rsaKey = (RSAKey) jwk;
        assertThat(rsaKey.isPrivate()).isFalse();
        assertThat(rsaKey.getPrivateExponent()).isNull();
        assertThat(rsaKey.getFirstPrimeFactor()).isNull();
        assertThat(rsaKey.getSecondPrimeFactor()).isNull();
        assertThat(rsaKey.getKeyID()).isEqualTo(keyMaterial.currentKeyId());
        assertThat(rsaKey.toPublicJWK().computeThumbprint().toString()).isEqualTo(rsaKey.getKeyID());
    }

    @Test
    void configuredTokenBeansIssueAndVerifyTokens() {
        UUID userId = UUID.randomUUID();
        String token = tokenIssuer.issue(userId, List.of(Role.ROLE_USER));

        var verified = jwtDecoder.decode(token);
        assertThat(verified.getSubject()).isEqualTo(userId.toString());
        assertThat(verified.getClaimAsStringList("roles")).containsExactly(Role.ROLE_USER.name());
    }
}
