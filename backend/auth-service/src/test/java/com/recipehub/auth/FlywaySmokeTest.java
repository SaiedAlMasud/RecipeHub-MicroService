package com.recipehub.auth;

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
    void appliesTestOnlyMigrationToTestDatabase() throws Exception {
        String url = requireEnv("AUTH_TEST_DB_URL");
        String username = requireEnv("AUTH_TEST_DB_USERNAME");
        String password = requireEnv("AUTH_TEST_DB_PASSWORD");

        if (!url.matches("^jdbc:postgresql://[^/]+/auth_db_test(\\?.*)?$")) {
            throw new IllegalStateException(
                    "AUTH_TEST_DB_URL must point to the auth_db_test database, refusing to clean: " + url);
        }

        Flyway flyway = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/test-migration")
                .cleanDisabled(false)
                .load();

        try {
            flyway.clean();
            flyway.migrate();

            try (Connection connection = DriverManager.getConnection(url, username, password);
                 Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery(
                         "SELECT to_regclass('public.flyway_smoke_test')")) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getString(1)).isEqualTo("flyway_smoke_test");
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
