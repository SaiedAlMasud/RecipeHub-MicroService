package com.recipehub.auth.jwt;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@Configuration
@EnableConfigurationProperties(AuthJwtProperties.class)
public class JwtConfiguration {

    @Bean
    @Profile("!test")
    JwtKeyMaterial jwtKeyMaterial(AuthJwtProperties properties) {
        return JwtKeyLoader.loadSigningMaterial(
                properties.getPrivateKeyPath(), properties.getPublicJwksPath());
    }

    @Bean
    TokenIssuer tokenIssuer(AuthJwtProperties properties, JwtKeyMaterial keyMaterial) {
        return new TokenIssuer(properties, keyMaterial, Clock.systemUTC());
    }

    @Bean
    JwtDecoder jwtDecoder(AuthJwtProperties properties, JwtKeyMaterial keyMaterial) {
        return JwtDecoderFactory.create(properties, keyMaterial.publicKeys(), Clock.systemUTC());
    }
}
