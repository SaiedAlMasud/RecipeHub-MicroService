package com.recipehub.testsupport.interaction;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class SecurityTestConfig {

    @Bean
    SecurityTestService securityTestService() {
        return new SecurityTestService();
    }

    @Bean
    SecurityTestController securityTestController(SecurityTestService securityTestService) {
        return new SecurityTestController(securityTestService);
    }
}
