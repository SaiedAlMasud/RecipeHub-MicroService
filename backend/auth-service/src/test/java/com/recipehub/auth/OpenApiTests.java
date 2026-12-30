package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@Tag("integration")
class OpenApiTests {

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void apiDocsEndpointReturnsOpenApiDocument() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/v3/api-docs"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.body())
                .contains("\"openapi\"")
                .contains("\"paths\"");
    }

    @Test
    void apiDocsMatchAuthPhaseEndpointsAndModelsWithoutPrivateFields() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/v3/api-docs"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);

        JsonNode document = objectMapper.readTree(response.body());
        assertThat(document.path("openapi").asString()).startsWith("3.");
        JsonNode paths = document.path("paths");

        assertOperations(paths, "/api/v1/auth/register", List.of("post"));
        assertOperations(paths, "/api/v1/auth/login", List.of("post"));
        assertOperations(paths, "/api/v1/auth/refresh", List.of("post"));
        assertOperations(paths, "/api/v1/auth/logout", List.of("post"));
        assertOperations(paths, "/api/v1/auth/logout-all", List.of("post"));
        assertOperations(paths, "/api/v1/users/me", List.of("get", "patch"));
        assertOperations(paths, "/api/v1/users/me/password", List.of("put"));
        assertOperations(paths, "/.well-known/jwks.json", List.of("get"));
        assertOperations(paths, "/internal/users", List.of("get"));

        JsonNode schemas = document.path("components").path("schemas");
        assertSchemaProperties(schemas, "AuthResponse",
                "accessToken", "tokenType", "expiresIn", "user");
        assertThat(schemas.path("AuthResponse").path("properties").has("refreshToken")).isFalse();

        assertSchemaProperties(schemas, "UserProfileResponse",
                "id", "email", "displayName", "avatarUrl", "roles", "createdAt");
        JsonNode profileProperties = schemas.path("UserProfileResponse").path("properties");
        assertThat(profileProperties.has("password")).isFalse();
        assertThat(profileProperties.has("passwordHash")).isFalse();

        assertSchemaProperties(schemas, "RegisterRequest",
                "displayName", "email", "password", "avatarUrl");
        assertSchemaProperties(schemas, "LoginRequest", "email", "password");
        assertSchemaProperties(schemas, "UpdateProfileRequest", "displayName", "avatarUrl");
        assertSchemaProperties(schemas, "PasswordChangeRequest",
                "currentPassword", "newPassword");
        assertSchemaProperties(schemas, "InternalUsersResponse", "users");
        assertSchemaProperties(schemas, "InternalUserSummary", "id", "displayName", "avatarUrl");
        assertSchemaProperties(schemas, "ApiError",
                "timestamp", "status", "code", "message", "details", "path", "requestId");
    }

    @Test
    void swaggerUiResourceIsReachable() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/swagger-ui/index.html"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("swagger");
    }

    private void assertOperations(JsonNode paths, String path, List<String> operations) {
        assertThat(paths.has(path)).as("OpenAPI path %s", path).isTrue();
        JsonNode pathItem = paths.path(path);
        for (String operation : operations) {
            assertThat(pathItem.has(operation))
                    .as("OpenAPI operation %s %s", operation.toUpperCase(), path)
                    .isTrue();
        }
    }

    private void assertSchemaProperties(JsonNode schemas, String schema, String... properties) {
        assertThat(schemas.has(schema)).as("OpenAPI schema %s", schema).isTrue();
        JsonNode schemaProperties = schemas.path(schema).path("properties");
        for (String property : properties) {
            assertThat(schemaProperties.has(property))
                    .as("OpenAPI schema %s property %s", schema, property)
                    .isTrue();
        }
    }
}
