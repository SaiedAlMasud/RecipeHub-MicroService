package com.recipehub.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import com.recipehub.auth.jwt.TokenIssuer;
import com.recipehub.auth.user.Role;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class, GlobalExceptionHandlingTests.TestController.class})
@Tag("integration")
class GlobalExceptionHandlingTests {

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TokenIssuer tokenIssuer;

    @Test
    void unexpectedErrorsReturnSafeEnvelopeWithoutInternalDetails() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/unexpected")
                .header("X-Request-Id", "test-request-123")
                .GET());

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.body())
                .contains("\"status\":500")
                .contains("\"code\":\"INTERNAL_ERROR\"")
                .contains("\"message\":\"Unexpected server error\"")
                .contains("\"path\":\"/test/errors/unexpected\"")
                .contains("\"requestId\":\"test-request-123\"")
                .contains("\"timestamp\":")
                .doesNotContain("sensitive internal detail")
                .doesNotContain("IllegalStateException")
                .doesNotContain("at com.recipehub");
    }

    @Test
    void generatedRequestIdIsReturnedWhenHeaderIsMissing() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/unexpected").GET());

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).containsPattern("\"requestId\":\"[0-9a-f-]{36}\"");
    }

    @Test
    void validationErrorsReturnValidationEnvelopeWithFieldDetails() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/validation")
                .header("Content-Type", "application/json")
                .header("X-Request-Id", "validation-id")
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"\"}")));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"status\":400")
                .contains("\"code\":\"VALIDATION_FAILED\"")
                .contains("\"message\":\"Request validation failed\"")
                .contains("\"field\":\"name\"")
                .contains("\"message\":\"must not be blank\"")
                .contains("\"requestId\":\"validation-id\"");
    }

    @Test
    void malformedJsonReturnsMalformedRequestEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/validation")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{not-json")));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"code\":\"MALFORMED_REQUEST\"")
                .contains("\"message\":\"Malformed request body\"")
                .doesNotContain("JsonParseException")
                .doesNotContain("at com.recipehub");
    }

    @Test
    void malformedPathParameterReturnsMalformedRequestEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/uuid/not-a-uuid").GET());

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"code\":\"MALFORMED_REQUEST\"")
                .contains("\"field\":\"id\"")
                .doesNotContain("MethodArgumentTypeMismatchException");
    }

    @Test
    void unknownPathReturnsNotFoundEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/missing").GET());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body())
                .contains("\"code\":\"RESOURCE_NOT_FOUND\"")
                .contains("\"message\":\"Resource not found\"");
    }

    @Test
    void unsupportedMethodReturnsMethodNotAllowedEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/only-get")
                .POST(HttpRequest.BodyPublishers.noBody()));

        assertThat(response.statusCode()).isEqualTo(405);
        assertThat(response.body())
                .contains("\"code\":\"METHOD_NOT_ALLOWED\"")
                .contains("\"message\":\"Method not allowed\"");
    }

    @Test
    void unsupportedMediaTypeReturnsUnsupportedMediaTypeEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/validation")
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("plain text")));

        assertThat(response.statusCode()).isEqualTo(415);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.body())
                .contains("\"status\":415")
                .contains("\"code\":\"UNSUPPORTED_MEDIA_TYPE\"")
                .contains("\"message\":\"Unsupported media type\"")
                .contains("\"path\":\"/test/errors/validation\"");
    }

    @Test
    void notAcceptableReturnsNotAcceptableEnvelope() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/accept")
                .header("Accept", "application/xml")
                .GET());

        assertThat(response.statusCode()).isEqualTo(406);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("application/json"));
        assertThat(response.body())
                .contains("\"status\":406")
                .contains("\"code\":\"NOT_ACCEPTABLE\"")
                .contains("\"message\":\"Not acceptable\"")
                .contains("\"path\":\"/test/errors/accept\"");
    }

    @Test
    void missingHeaderReturnsValidationEnvelopeWithHeaderDetail() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/missing-header").GET());

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"code\":\"VALIDATION_FAILED\"")
                .contains("\"field\":\"X-Required\"")
                .contains("\"message\":\"is required\"");
    }

    @Test
    void methodParameterValidationReturnsValidationEnvelopeWithParameterDetail() throws Exception {
        HttpResponse<String> response = send(request("/test/errors/param-validation?page=0").GET());

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"code\":\"VALIDATION_FAILED\"")
                .contains("\"field\":\"page\"")
                .contains("must be greater than or equal to 1");
    }

    @Test
    void invalidRequestIdIsReplacedWithGeneratedId() throws Exception {
        String invalidRequestId = "invalid_request_id_with_spaces_and_more_than_64_characters_12345";
        HttpResponse<String> response = send(request("/test/errors/unexpected")
                .header("X-Request-Id", invalidRequestId)
                .GET());

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body())
                .doesNotContain(invalidRequestId)
                .containsPattern("\"requestId\":\"[0-9a-f-]{36}\"");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + tokenIssuer.issue(
                        UUID.randomUUID(), java.util.List.of(Role.ROLE_USER)))
                .header("Origin", "http://localhost:5173");
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    record TestPayload(@NotBlank(message = "must not be blank") String name) {
    }

    @RestController
    static class TestController {

        @GetMapping("/test/errors/unexpected")
        String unexpected() {
            throw new IllegalStateException("sensitive internal detail: db password=hunter2");
        }

        @PostMapping("/test/errors/validation")
        void validation(@Valid @RequestBody TestPayload payload) {
        }

        @GetMapping("/test/errors/uuid/{id}")
        void uuid(@PathVariable UUID id) {
        }

        @GetMapping("/test/errors/only-get")
        void onlyGet() {
        }

        @GetMapping("/test/errors/accept")
        TestPayload accept() {
            return new TestPayload("ok");
        }

        @GetMapping("/test/errors/missing-header")
        void missingHeader(@RequestHeader("X-Required") String value) {
        }

        @GetMapping("/test/errors/param-validation")
        void paramValidation(@RequestParam("page") @Min(1) int page) {
        }
    }
}
