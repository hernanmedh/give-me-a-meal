package com.givemeameal.recipes;

import com.givemeameal.support.PostgresRecipeSupport;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeAvailabilityApiIT {
    @Test
    void comparesOnlyEligibleStockAtThePantryLocalDate() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Chicken");
            var path = "/" + recipe + "/availability";
            server.clock.now = Instant.parse("2026-11-24T01:00:00Z");
            server.pantry("alice");
            server.admin.sql("UPDATE pantry SET time_zone = 'America/Los_Angeles'").update();
            server.ok("alice", "POST", "/stock/additions", Map.of(
                    "ingredientName", "Chicken", "quantity", "100", "unit", "g",
                    "location", "REFRIGERATOR", "expiryDate", "2026-11-23"), 201);
            server.ok("alice", "POST", "/stock/additions", Map.of(
                    "ingredientName", "Chicken", "quantity", "900", "unit", "g", "expiryDate", "2026-11-22"), 201);
            server.add("alice", "Chicken", "200", "g");
            server.add("alice", "Chicken", "5", "kg");
            server.add("bob", "Chicken", "50", "kg");
            long events = server.count("pantry_inventory_event", "alice");
            var response = server.recipe("alice", path).expect(200);
            assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
            var alice = response.json().path("items").get(0);
            assertThat(alice.path("status").asString()).isEqualTo("PARTLY_AVAILABLE");
            assertThat(alice.path("requiredQuantity").asString()).isEqualTo("500.000");
            assertThat(alice.path("shortageQuantity").asString()).isEqualTo("200.000");
            assertThat(alice.path("otherUnitStockPresent").asBoolean()).isFalse();
            var bob = server.recipe("bob", path).expect(200).json().path("items").get(0);
            assertThat(bob.path("status").asString()).isEqualTo("MISSING");
            assertThat(bob.path("otherUnitStockPresent").asBoolean()).isTrue();
            assertThat(server.recipe("new-user", path).expect(200).json().path("items").get(0)
                    .path("status").asString()).isEqualTo("MISSING");
            assertThat(server.admin.sql("SELECT count(*) FROM pantry_owner WHERE subject = 'new-user'")
                    .query(Long.class).single()).isZero();
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(events);
            server.add("alice", "Chicken", "200", "g");
            assertThat(server.recipe("alice", path).expect(200).json().path("items").get(0)
                    .path("status").asString()).isEqualTo("AVAILABLE");

            server.recipe(null, path).expect(401);
            server.admin.sql("REVOKE SELECT ON pantry_stock FROM pantry_runtime").update();
            assertThat(server.recipe("alice", path).expect(503).json().path("code").asString())
                    .isEqualTo("PANTRY_COMPARISON_UNAVAILABLE");
            server.recipe("alice", "/" + recipe).expect(200);
            server.admin.sql("UPDATE recipe SET published = false WHERE id = :id").param("id", recipe).update();
            server.recipe("alice", path).expect(404);
        }
    }
}
