package com.recipehub.interaction;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class TestDatabaseConfig {

    @Bean
    FlywayMigrationStrategy cleanAndMigrate(DataSource dataSource) {
        return flyway -> {
            requireTestDatabase(dataSource);
            flyway.clean();
            flyway.migrate();
        };
    }

    private static void requireTestDatabase(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            if (!url.matches("^jdbc:postgresql://[^/]+/interaction_db_test(\\?.*)?$")) {
                throw new IllegalStateException(
                        "Tests refuse to clean a non-test database: " + url);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to verify the test database", exception);
        }
    }
}
