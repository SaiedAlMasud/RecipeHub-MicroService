package com.recipehub.auth;

import java.security.SecureRandom;
import java.util.Base64;

import com.recipehub.auth.throttle.LoginThrottleHasher;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
class TestThrottleConfig {

    @Bean
    LoginThrottleHasher loginThrottleHasher() {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        return new LoginThrottleHasher(Base64.getEncoder().encodeToString(secret));
    }
}
