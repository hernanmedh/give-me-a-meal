package com.givemeameal.acceptance;

import com.givemeameal.GiveMeAMealApplication;
import com.givemeameal.proposals.application.InterpretationPort;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

final class PantryAcceptanceServer implements AutoCloseable {
    private final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    private ServletWebServerApplicationContext application;
    private String base;

    void start() {
        postgres.start();
        application = (ServletWebServerApplicationContext) new SpringApplicationBuilder(
                GiveMeAMealApplication.class, TestBoundary.class)
                .properties("server.port=0", "PANTRY_DATABASE_URL=" + postgres.getJdbcUrl(),
                        "PANTRY_DATABASE_USER=" + postgres.getUsername(),
                        "PANTRY_DATABASE_PASSWORD=" + postgres.getPassword(),
                        "PANTRY_MIGRATION_USER=" + postgres.getUsername(),
                        "PANTRY_MIGRATION_PASSWORD=" + postgres.getPassword(),
                        "PANTRY_JWT_ISSUER=https://issuer.example", "PANTRY_JWT_AUDIENCE=pantry",
                        "PANTRY_PROPOSAL_FINGERPRINT_SECRET=test-only-test-only-test-only-test-only")
                .run();
        base = "http://localhost:" + application.getWebServer().getPort() + "/v1/pantry";
    }

    @Override
    public void close() {
        if (application != null) {
            application.close();
        }
        postgres.stop();
    }

    String sendAs(String token, String method, String path, String body, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(base + path)).header("Authorization", "Bearer " + token);
        if (body == null) {
            builder.GET();
        } else {
            builder.header("Idempotency-Key", UUID.randomUUID().toString())
                    .header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(status);
            return response.body();
        }
    }

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    static class TestBoundary {
        @Bean
        JwtDecoder testDecoder() {
            return token -> Jwt.withTokenValue(token).header("alg", "test").issuer("https://issuer.example")
                    .subject(token).expiresAt(Instant.now().plusSeconds(300)).build();
        }

        @Bean
        InterpretationPort fakeInterpretation() {
            return instruction -> List.of(new InterpretationPort.Candidate("ADD", "avocados", "2", "count", null, null),
                    instruction.contains("discarded")
                            ? new InterpretationPort.Candidate("DISCARD", "chicken", "2", "g", null, null)
                            : new InterpretationPort.Candidate("ADD", "chicken", "500", "g", null, null));
        }
    }
}
