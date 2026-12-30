package com.recipehub.interaction;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class FlywaySmokeTest {

    @Test
    void appliesRealMigrationsToTestDatabase() throws Exception {
        String url = requireEnv("INTERACTION_TEST_DB_URL");
        String username = requireEnv("INTERACTION_TEST_DB_USERNAME");
        String password = requireEnv("INTERACTION_TEST_DB_PASSWORD");

        if (!url.matches("^jdbc:postgresql://[^/]+/interaction_db_test(\\?.*)?$")) {
            throw new IllegalStateException(
                    "INTERACTION_TEST_DB_URL must point to the interaction_db_test database, refusing to clean: " + url);
        }

        Flyway flyway = Flyway.configure()
                .dataSource(url, username, password)
                .defaultSchema("flyway_smoke")
                .locations("classpath:db/migration")
                .cleanDisabled(false)
                .load();

        try {
            flyway.clean();
            flyway.migrate();

            try (Connection connection = DriverManager.getConnection(url, username, password);
                 Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery(
                         "SELECT to_regclass('flyway_smoke.favorites') IS NOT NULL")) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getBoolean(1)).isTrue();
            }
        } finally {
            flyway.clean();
        }
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing required environment variable " + name
                            + ". Load .env (copy .env.example) and run the local PostgreSQL setup script first.");
        }
        return value;
    }
}
