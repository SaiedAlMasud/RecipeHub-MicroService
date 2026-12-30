package com.recipehub.auth.throttle;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!test")
@EnableConfigurationProperties(AuthThrottleProperties.class)
public class LoginThrottleConfiguration {

    @Bean
    LoginThrottleHasher loginThrottleHasher(AuthThrottleProperties properties) {
        return new LoginThrottleHasher(properties.getHmacSecret());
    }
}
