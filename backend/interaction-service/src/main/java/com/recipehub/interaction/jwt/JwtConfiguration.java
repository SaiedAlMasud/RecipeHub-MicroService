package com.recipehub.interaction.jwt;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfiguration {

    @Bean
    @Profile("!test")
    JwtKeySet jwtKeySet(JwtProperties properties) {
        return JwtKeyLoader.loadPublicKeys(properties.getPublicJwksPath());
    }

    @Bean
    JwtDecoder jwtDecoder(JwtProperties properties, JwtKeySet publicKeys) {
        return JwtDecoderFactory.create(properties, publicKeys, Clock.systemUTC());
    }
}
