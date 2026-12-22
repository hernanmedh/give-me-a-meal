package com.givemeameal.recipes;

import com.givemeameal.support.PostgresRecipeSupport;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeCookingApiIT {
    @Test
    void scopeDoesNotProvisionPantryAndWorksWithAnEmptyCatalogue() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            server.hidePublishedRecipes();
            assertThat(server.ok("alice", "GET", "/scope", null, 200).path("pantryScope").isNull()).isTrue();
            assertThat(server.admin.sql("SELECT count(*) FROM pantry").query(Long.class).single()).isZero();
            var pantry = server.pantry("alice");
            assertThat(server.ok("alice", "GET", "/scope", null, 200).path("pantryScope").asString())
                    .isEqualTo(pantry.toString());
            server.admin.sql("REVOKE SELECT ON pantry FROM pantry_runtime").update();
            assertThat(server.ok("alice", "GET", "/scope", null, 503).path("code").asString())
                    .isEqualTo("PANTRY_COMPARISON_UNAVAILABLE");
        }
    }

    @Test
    void deductsSoonestExpiryFirstAndWritesGroupedHistory() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Fixture chicken");
            var pantry = server.pantry("alice");
            var early = server.ok("alice", "POST", "/stock/additions", Map.of(
                    "ingredientName", "Chicken", "quantity", "300", "unit", "g",
                    "location", "REFRIGERATOR", "expiryDate", "2026-11-23"), 201).path("stock");
            var late = server.add("alice", "Chicken", "400", "g");
            var version = server.recipe("alice", "/" + recipe).expect(200).json().path("recipeVersion").asString();
            var availability = server.recipe("alice", "/" + recipe + "/availability").expect(200).json();
            assertThat(availability.path("recipeVersion").asString()).isEqualTo(version);
            assertThat(availability.path("pantryScope").asString()).isEqualTo(pantry.toString());
            var key = UUID.randomUUID();
            var result = server.cook("alice", recipe, pantry, version, key, null).expect(200).json();
            assertThat(result.path("outcome").asString()).isEqualTo("APPLIED");
            var deductions = result.path("deductions");
            assertThat(deductions.size()).isEqualTo(2);
            assertThat(deductions.get(0).path("stockId").asString()).isEqualTo(early.path("id").asString());
            assertThat(deductions.get(0).path("quantity").asString()).isEqualTo("300.000");
            assertThat(deductions.get(1).path("stockId").asString()).isEqualTo(late.path("id").asString());
            assertThat(deductions.get(1).path("quantity").asString()).isEqualTo("200.000");
            var events = server.ok("alice", "GET", "/history", null, 200).path("items");
            for (int i = 0; i < 2; i++) {
                assertThat(events.get(i).path("source").asString()).isEqualTo("RECIPE_COOKING");
                assertThat(events.get(i).path("operationGroupId").asString()).isEqualTo(key.toString());
                assertThat(events.get(i).path("recipeTitle").asString()).isEqualTo("Fixture chicken");
            }
            assertThat(events.get(2).path("source").asString()).isEqualTo("MANUAL");
        }
    }

    @Test
    void allowsExplicitRecordingWithAnEmptyPantry() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Fixture chicken");
            var pantry = server.pantry("alice");
            var version = server.recipe("alice", "/" + recipe).expect(200).json().path("recipeVersion").asString();
            var key = UUID.randomUUID();
            var preview = server.cook("alice", recipe, pantry, version, key, null).expect(200).json();
            assertThat(preview.path("outcome").asString()).isEqualTo("CONFIRMATION_REQUIRED");
            assertThat(preview.path("totals").get(0).path("missing").asString()).isEqualTo("500.000");
            assertThat(server.count("pantry_inventory_event", "alice")).isZero();
            var result = server.cook("alice", recipe, pantry, version,
                    UUID.fromString(preview.path("confirmationKey").asString()), key).expect(200).json();
            assertThat(result.path("outcome").asString()).isEqualTo("APPLIED");
            assertThat(result.path("deductions").size()).isZero();
            assertThat(server.count("pantry_inventory_event", "alice")).isZero();
        }
    }
}
