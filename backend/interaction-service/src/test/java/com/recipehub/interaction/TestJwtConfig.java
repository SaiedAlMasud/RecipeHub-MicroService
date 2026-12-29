package com.recipehub.interaction;

import com.recipehub.interaction.jwt.JwtKeySet;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class TestJwtConfig {

    @Bean
    TestJwtSupport.TestKeyMaterial testJwtKeyMaterial() {
        return TestJwtSupport.generate();
    }

    @Bean
    JwtKeySet jwtKeySet(TestJwtSupport.TestKeyMaterial material) {
        return material.publicKeys();
    }
}
