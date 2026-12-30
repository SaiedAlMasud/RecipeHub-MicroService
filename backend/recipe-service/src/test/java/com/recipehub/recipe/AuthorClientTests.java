package com.recipehub.recipe;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.recipehub.recipe.dto.AuthorSummary;
import com.recipehub.recipe.service.AuthorClient;
import com.recipehub.recipe.service.AuthorEnricher;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class AuthorClientTests {

    private HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> receivedKey = new AtomicReference<>();
    private final AtomicReference<String> receivedRequestId = new AtomicReference<>();
    private final AtomicReference<String> receivedQuery = new AtomicReference<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/users", this::handle);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        calls.incrementAndGet();
        receivedKey.set(exchange.getRequestHeaders().getFirst("X-Internal-Api-Key"));
        receivedRequestId.set(exchange.getRequestHeaders().getFirst("X-Request-Id"));
        receivedQuery.set(exchange.getRequestURI().getRawQuery());
        String response = """
                {"users":[
                  {"id":"%s","displayName":"Known Cook","avatarUrl":"https://example.com/a.png"}
                ]}
                """.formatted(FIRST_ID);
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static final UUID FIRST_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SECOND_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    @Test
    void sendsInternalKeyAndCachesSuccessfulLookupsAndFallsBackForMissing() {
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        AuthorClient client = new AuthorClient(baseUrl, "secret-key", Duration.ofSeconds(60));
        AuthorEnricher enricher = new AuthorEnricher(client);

        Map<UUID, AuthorSummary> first = enricher.enrich(List.of(FIRST_ID, SECOND_ID));
        assertThat(calls.get()).isEqualTo(1);
        assertThat(receivedKey.get()).isEqualTo("secret-key");
        assertThat(receivedRequestId.get()).isNotBlank();
        assertThat(receivedQuery.get()).contains(FIRST_ID.toString()).contains(SECOND_ID.toString());
        assertThat(first.get(FIRST_ID).displayName()).isEqualTo("Known Cook");
        assertThat(first.get(FIRST_ID).avatarUrl()).isEqualTo("https://example.com/a.png");
        assertThat(first.get(SECOND_ID).displayName()).isEqualTo("Unknown cook");
        assertThat(first.get(SECOND_ID).avatarUrl()).isNull();

        Map<UUID, AuthorSummary> second = enricher.enrich(List.of(FIRST_ID));
        assertThat(second.get(FIRST_ID).displayName()).isEqualTo("Known Cook");
        assertThat(calls.get()).isEqualTo(1);

        Map<UUID, AuthorSummary> third = enricher.enrich(List.of(FIRST_ID, SECOND_ID));
        assertThat(third.get(FIRST_ID).displayName()).isEqualTo("Known Cook");
        assertThat(third.get(SECOND_ID).displayName()).isEqualTo("Unknown cook");
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void unreachableAuthServiceReturnsFallbackWithoutThrowing() {
        AuthorClient client = new AuthorClient(
                "http://127.0.0.1:1", "secret-key", Duration.ofSeconds(60));
        AuthorEnricher enricher = new AuthorEnricher(client);

        AuthorSummary summary = enricher.one(FIRST_ID);
        assertThat(summary.id()).isEqualTo(FIRST_ID);
        assertThat(summary.displayName()).isEqualTo("Unknown cook");
        assertThat(summary.avatarUrl()).isNull();
    }
}
