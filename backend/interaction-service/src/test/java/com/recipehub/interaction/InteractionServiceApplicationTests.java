package com.recipehub.interaction;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class})
class InteractionServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
