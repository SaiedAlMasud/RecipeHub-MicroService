package com.recipehub.interaction;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class})
@Tag("integration")
class InteractionServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
