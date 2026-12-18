package com.givemeameal.support;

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
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

/** Real HTTP, signature validation, Flyway and least-privilege PostgreSQL fixture. */
public class PostgresPantrySupport implements AutoCloseable {
    public static final String ISSUER = "https://issuer.example";
    public static final JsonMapper JSON = new JsonMapper();
    public static final RSAKey KEY = key();
    public final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    public JdbcClient admin;
    public JdbcClient runtime;
    public ServletWebServerApplicationContext app;
    public final TestClock clock = new TestClock();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private String base;

    public void start() throws Exception {
        postgres.start();
        var ds = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        admin = JdbcClient.create(ds);
        Flyway.configure().dataSource(ds).load().migrate();
        admin.sql("CREATE ROLE pantry_runtime LOGIN PASSWORD 'fixture-only'").update();
        String grants;
        try (var stream = GiveMeAMealApplication.class.getResourceAsStream("/db/runtime-grants.sql")) {
            grants = new String(Objects.requireNonNull(stream).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        for (String statement : grants.replace(":runtime_role", "pantry_runtime").split(";")) {
            if (!statement.isBlank()) admin.sql(statement).update();
        }
        runtime = JdbcClient.create(new DriverManagerDataSource(postgres.getJdbcUrl(), "pantry_runtime", "fixture-only"));
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(GiveMeAMealApplication.class, Boundary.class)
                .initializers(context -> context.getBeanFactory().registerSingleton("testClock", clock))
                .properties("server.port=0", "spring.main.banner-mode=off", "logging.level.root=WARN",
                        "PANTRY_DATABASE_URL=" + postgres.getJdbcUrl(), "PANTRY_DATABASE_USER=pantry_runtime",
                        "PANTRY_DATABASE_PASSWORD=fixture-only", "PANTRY_MIGRATION_USER=" + postgres.getUsername(),
                        "PANTRY_MIGRATION_PASSWORD=" + postgres.getPassword(), "PANTRY_JWT_ISSUER=" + ISSUER,
                        "PANTRY_JWT_AUDIENCE=pantry", "PANTRY_PROPOSAL_FINGERPRINT_SECRET=fixture-only-secret-at-least-32-bytes")
                .run();
        base = "http://localhost:" + app.getWebServer().getPort();
    }

    public Response request(String owner, String method, String path, Object body) {
        return requestToken(owner == null ? null : token(owner), method, path, body, UUID.randomUUID());
    }
    public Response request(String owner, String method, String path, Object body, UUID key) {
        return requestToken(token(owner), method, path, body, key);
    }
    public Response requestToken(String token, String method, String path, Object body, UUID key) {
        return requestEndpoint(token, method, "/v1/pantry" + path, body, key);
    }

    protected Response requestEndpoint(String token, String method, String path, Object body, UUID key) {
        try {
            var builder = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(20));
            if (token != null) builder.header("Authorization", "Bearer " + token);
            builder.header("Content-Type", "application/json").header("Idempotency-Key", key.toString());
            builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body instanceof String s ? s : JSON.writeValueAsString(body)));
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(), response.body(), response.headers());
        } catch (Exception error) { throw new IllegalStateException(error); }
    }
    public JsonNode ok(String owner, String method, String path, Object body, int status) {
        return request(owner, method, path, body).expect(status).json();
    }
    public JsonNode add(String owner, String name, String quantity, String unit) {
        var response = request(owner, "POST", "/stock/additions", Map.of("ingredientName", name, "quantity", quantity, "unit", unit));
        assertThat(response.status).isIn(200, 201);
        return response.json().path("stock");
    }
    public UUID pantry(String owner) {
        ok(owner, "GET", "/stock", null, 200);
        return admin.sql("SELECT p.id FROM pantry p JOIN pantry_owner o ON o.id=p.owner_id WHERE o.subject=:owner")
                .param("owner", owner).query(UUID.class).single();
    }
    public long count(String table, String owner) {
        return admin.sql("SELECT count(*) FROM " + table + " WHERE pantry_id=:pantry")
                .param("pantry", pantry(owner)).query(Long.class).single();
    }
    public Object deduction(JsonNode stock, String amount, String action) {
        var key = new LinkedHashMap<String, Object>();
        for (String field : List.of("ingredientId", "unit", "location", "expiryDate")) {
            key.put(field, stock.path(field).isNull() || stock.path(field).isMissingNode() ? null : stock.path(field).asString());
        }
        return Map.of("operation", action, "quantity", amount, "unit", stock.path("unit").asString(), "reviewedKey", key);
    }
    /** Both requests demonstrably wait on a database lock before release; no timing sleeps. */
    public List<Response> overlap(UUID pantry, Supplier<Response> first, Supplier<Response> second) throws Exception {
        try (var connection = java.sql.DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var executor = Executors.newFixedThreadPool(2)) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT id FROM pantry WHERE id=? FOR UPDATE")) {
                lock.setObject(1, pantry); lock.executeQuery().close();
            }
            var a = executor.submit(first::get);
            var b = executor.submit(second::get);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean waiting = false;
            while (System.nanoTime() < deadline) {
                long blocked = admin.sql("SELECT count(*) FROM pg_stat_activity WHERE usename='pantry_runtime' AND wait_event_type='Lock'")
                        .query(Long.class).single();
                if (blocked >= 2) { waiting = true; break; }
                Thread.onSpinWait();
            }
            connection.commit();
            assertThat(waiting).as("both independent requests overlapped at a PostgreSQL lock").isTrue();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        }
    }
    public static String token(String owner) { return token(owner, ISSUER, "pantry", Instant.now().minusSeconds(10), Instant.now().plusSeconds(300), KEY); }
    public static String token(String owner, String issuer, String audience, Instant notBefore, Instant expires, RSAKey key) {
        try {
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder().issuer(issuer)
                    .subject(owner).audience(audience).notBeforeTime(Date.from(notBefore)).expirationTime(Date.from(expires)).build());
            jwt.sign(new RSASSASigner(key)); return jwt.serialize();
        } catch (Exception error) { throw new IllegalStateException(error); }
    }
    public static RSAKey key() { try { return new RSAKeyGenerator(2048).generate(); } catch (Exception e) { throw new IllegalStateException(e); } }
    @Override public void close() { if (app != null) app.close(); http.close(); postgres.stop(); }
    public record Response(int status, String body, HttpHeaders headers) {
        public Response expect(int expected) { assertThat(status).as(body).isEqualTo(expected); return this; }
        public JsonNode json() { return JSON.readTree(body); }
    }
    public static final class TestClock extends Clock {
        public volatile Instant now = Instant.parse("2026-11-23T12:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    public static class Boundary {
        @Bean @Primary Clock controlledClock(TestClock clock) { return clock; }
        @Bean JwtDecoder testDecoder() throws Exception {
            var decoder = NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER),
                    new JwtClaimValidator<List<String>>("aud", audiences -> audiences != null && audiences.contains("pantry"))));
            return decoder;
        }
        @Bean InterpretationPort fakeInterpretation() {
            return instruction -> {
                if (instruction.equals("unavailable")) throw new IllegalStateException("provider secret diagnostic");
                if (instruction.equals("unsupported")) return List.of();
                if (instruction.equals("ambiguous")) return List.of(new InterpretationPort.Candidate("ADD", "peppers", null, null, null, null));
                if (instruction.equals("missing")) return List.of(new InterpretationPort.Candidate("ADD", "chicken", null, null, null, null));
                if (instruction.startsWith("consume") || instruction.startsWith("discard")) {
                    var words = instruction.split(" ");
                    return List.of(new InterpretationPort.Candidate(words[0].equals("consume") ? "CONSUME" : "DISCARD", "chicken", words[1], "g", null, null),
                            new InterpretationPort.Candidate("ADD", words[2], "2", "count", null, null));
                }
                return List.of(new InterpretationPort.Candidate("ADD", "avocados", "2", "count", null, null),
                        instruction.contains("discarded") ? new InterpretationPort.Candidate("DISCARD", "chicken", "2", "g", null, null)
                                : new InterpretationPort.Candidate("ADD", "chicken", "500", "g", null, null));
            };
        }
    }
}
