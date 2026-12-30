package com.recipehub.recipe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, InternalApiKeyFilterTests.InternalProbeController.class})
@Tag("integration")
class InternalApiKeyFilterTests {

    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private InternalProbeController probe;

    @Test
    void internalRouteRequiresExactApiKeyAndIsNotReachableAnonymously() throws Exception {
        int before = probe.calls.get();

        HttpResponse<String> missing = client.send(
                HttpRequest.newBuilder().uri(uri()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertUnauthorized(missing);
        assertThat(probe.calls.get()).isEqualTo(before);

        HttpResponse<String> wrong = client.send(
                HttpRequest.newBuilder().uri(uri())
                        .header("X-Internal-Api-Key", "wrong")
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertUnauthorized(wrong);
        assertThat(probe.calls.get()).isEqualTo(before);

        HttpResponse<String> valid = client.send(
                HttpRequest.newBuilder().uri(uri())
                        .header("X-Internal-Api-Key", "test-internal-key")
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(valid.body()).contains("\"internal\":true");
        assertThat(probe.calls.get()).isEqualTo(before + 1);
    }

    private URI uri() {
        return URI.create("http://127.0.0.1:" + port + "/internal/test");
    }

    private void assertUnauthorized(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body())
                .contains("\"code\":\"INTERNAL_UNAUTHORIZED\"")
                .contains("\"path\":\"/internal/test\"")
                .doesNotContain("probe-secret");
    }

    @RestController
    static class InternalProbeController {

        final AtomicInteger calls = new AtomicInteger();

        @GetMapping("/internal/test")
        Map<String, Object> probe() {
            calls.incrementAndGet();
            return Map.of("internal", true);
        }
    }
}
