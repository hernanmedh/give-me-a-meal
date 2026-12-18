package com.givemeameal.demo;

import com.givemeameal.GiveMeAMealApplication;
import com.givemeameal.proposals.application.InterpretationPort;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import org.flywaydb.core.Flyway;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** Disposable, loopback-only demo. This source set never enters bootJar. */
public final class PantryDemo {
    private static final String ISSUER = "https://pantry-demo.invalid";
    private static final RSAKey KEY = key();
    private static final String ANDROID_DEMO_TOKEN = "pantry-local-demo-alice";

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getProperty("pantry.demo.port", "8080"));
        var postgres = new PostgreSQLContainer("postgres:17").withDatabaseName("pantry_demo")
                .withUsername("pantry_demo_owner").withPassword("pantry-demo-owner-only");
        postgres.start();
        ServletWebServerApplicationContext app = null;
        try {
            var data = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            Flyway.configure().dataSource(data).load().migrate();
            var jdbc = JdbcClient.create(data);
            jdbc.sql("""
                    UPDATE recipe SET published = true, permission_reference = 'Disposable demo only'
                    WHERE source_reference = 'Original GiveMeAMeal draft' AND NOT published
                    """).update();
            jdbc.sql("CREATE ROLE pantry_demo_runtime LOGIN PASSWORD 'pantry-demo-runtime-only'").update();
            try (var stream = Objects.requireNonNull(PantryDemo.class.getResourceAsStream("/db/runtime-grants.sql"))) {
                var grants = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                for (String statement : grants.replace(":runtime_role", "pantry_demo_runtime").split(";")) {
                    if (!statement.isBlank()) jdbc.sql(statement).update();
                }
            }
            app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(GiveMeAMealApplication.class, DemoBoundary.class)
                    .run("--server.address=127.0.0.1", "--server.port=" + port, "--spring.profiles.active=pantry-demo",
                            "--PANTRY_DATABASE_URL=" + postgres.getJdbcUrl(), "--PANTRY_DATABASE_USER=pantry_demo_runtime",
                            "--PANTRY_DATABASE_PASSWORD=pantry-demo-runtime-only", "--PANTRY_MIGRATION_USER=" + postgres.getUsername(),
                            "--PANTRY_MIGRATION_PASSWORD=" + postgres.getPassword(), "--PANTRY_JWT_ISSUER=" + ISSUER,
                            "--PANTRY_JWT_AUDIENCE=pantry", "--PANTRY_PROPOSAL_FINGERPRINT_SECRET=" + UUID.randomUUID() + UUID.randomUUID());
            var base = "http://localhost:" + app.getWebServer().getPort();
            Instant expires = Instant.now().plus(Duration.ofHours(12));
            String alice = token("demo-alice", expires), bob = token("demo-bob", expires);
            Path output = Path.of("build", "demo", "session.json").toAbsolutePath();
            Files.createDirectories(output.getParent());
            Files.writeString(output, new JsonMapper().writerWithDefaultPrettyPrinter().writeValueAsString(Map.of(
                    "apiUrl", base, "androidEmulatorApiUrl", "http://10.0.2.2:" + port,
                    "aliceToken", alice, "bobToken", bob, "expiresAt", expires.toString(),
                    "sampleInstruction", "I bought 2 avocados and 500 g of chicken")));
            verify(base, alice);
            System.out.println("\nPantry demo ready: " + base);
            System.out.println("Test tokens and connection values: " + output);
            System.out.println("Sample interpretation only; no OpenAI requests. Demo stock resets when stopped.");
            if (!Arrays.asList(args).contains("--verify")) {
                var running = app;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> { running.close(); postgres.stop(); }));
                new CountDownLatch(1).await();
            }
        } finally {
            if (app != null) app.close();
            postgres.stop();
        }
    }

    private static void verify(String base, String token) throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var uri = URI.create(base + "/v1/pantry/stock");
            var authorized = client.send(HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token).build(), HttpResponse.BodyHandlers.ofString());
            var anonymous = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
            var androidDemo = client.send(HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + ANDROID_DEMO_TOKEN).build(), HttpResponse.BodyHandlers.ofString());
            if (authorized.statusCode() != 200 || anonymous.statusCode() != 401 || androidDemo.statusCode() != 200) {
                throw new IllegalStateException("Demo authentication smoke check failed");
            }
        }
    }

    private static RSAKey key() {
        try { return new RSAKeyGenerator(2048).generate(); }
        catch (Exception error) { throw new IllegalStateException("Cannot generate demo key", error); }
    }
    private static String token(String subject, Instant expires) throws Exception {
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder()
                .issuer(ISSUER).subject(subject).audience("pantry").notBeforeTime(Date.from(Instant.now().minusSeconds(5)))
                .expirationTime(Date.from(expires)).build());
        jwt.sign(new RSASSASigner(KEY));
        return jwt.serialize();
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class DemoBoundary {
        @Bean JwtDecoder demoDecoder() throws Exception {
            var decoder = NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER),
                    new JwtClaimValidator<List<String>>("aud", values -> values != null && values.contains("pantry"))));
            // This fixed shortcut exists only in the loopback-only demo source set.
            return supplied -> {
                if (!ANDROID_DEMO_TOKEN.equals(supplied)) return decoder.decode(supplied);
                try {
                    return decoder.decode(token("demo-alice", Instant.now().plus(Duration.ofHours(12))));
                } catch (Exception failure) {
                    throw new org.springframework.security.oauth2.jwt.JwtException("Demo sign-in unavailable");
                }
            };
        }
        @Bean InterpretationPort demoInterpretation() {
            return instruction -> {
                String text = instruction.trim().replaceAll("[.!]$", "");
                if (!text.equalsIgnoreCase("I bought 2 avocados and 500 g of chicken")
                        && !text.equalsIgnoreCase("I bought two avocados and 500 g of chicken")) return List.of();
                return List.of(new InterpretationPort.Candidate("ADD", "avocados", "2", "count", null, null),
                        new InterpretationPort.Candidate("ADD", "chicken", "500", "g", null, null));
            };
        }
    }
}
