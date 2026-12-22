package com.givemeameal.recipes;

import com.givemeameal.support.PostgresRecipeSupport;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeCookingRecoveryIT {
    @Test
    void rechecksPreviewAndReplaysConfirmedPartialDeductionAfterUnpublication() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Fixture chicken");
            var pantry = server.pantry("alice");
            var version = server.recipe("alice", "/" + recipe).expect(200).json().path("recipeVersion").asString();
            server.add("alice", "Chicken", "300", "g");
            var firstKey = UUID.randomUUID();
            var first = server.cook("alice", recipe, pantry, version, firstKey, null).expect(200);
            assertThat(first.json().path("outcome").asString()).isEqualTo("CONFIRMATION_REQUIRED");
            assertThat(server.cook("alice", recipe, pantry, "0".repeat(64), firstKey, null).expect(409)
                    .json().path("code").asString()).isEqualTo("IDEMPOTENCY_CONFLICT");
            assertThat(server.cook("alice", recipe, pantry, version, UUID.randomUUID(), firstKey).expect(400)
                    .json().path("code").asString()).isEqualTo("INVALID_COOKING_REQUEST");
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(1);
            server.add("alice", "Chicken", "50", "g");
            assertThat(server.cook("alice", recipe, pantry, version, firstKey, null).body()).isEqualTo(first.body());
            var refreshedKey = UUID.fromString(first.json().path("confirmationKey").asString());
            var refreshed = server.cook("alice", recipe, pantry, version, refreshedKey, firstKey).expect(200).json();
            assertThat(refreshed.path("outcome").asString()).isEqualTo("CONFIRMATION_REQUIRED");
            assertThat(refreshed.path("totals").get(0).path("deduct").asString()).isEqualTo("350.000");
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(2);
            var confirmKey = UUID.fromString(refreshed.path("confirmationKey").asString());
            var results = server.overlap(pantry,
                    () -> server.cook("alice", recipe, pantry, version, confirmKey, refreshedKey),
                    () -> server.cook("alice", recipe, pantry, version, confirmKey, refreshedKey));
            var confirmed = results.getFirst().expect(200);
            assertThat(confirmed.json().path("outcome").asString()).isEqualTo("APPLIED");
            assertThat(results.getLast().expect(200).body()).isEqualTo(confirmed.body());
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(3);
            server.admin.sql("UPDATE recipe SET published = false WHERE id = :id").param("id", recipe).update();
            assertThat(server.ok("alice", "GET", "/scope", null, 200).path("pantryScope").asString()).isEqualTo(pantry.toString());
            assertThat(server.cook("alice", recipe, pantry, version, confirmKey, refreshedKey).body()).isEqualTo(confirmed.body());
            assertThat(server.cook("bob", recipe, pantry, version, confirmKey, refreshedKey).expect(409)
                    .json().path("code").asString()).isEqualTo("PANTRY_SCOPE_MISMATCH");
            var changed = server.cook("alice", recipe, pantry, version, UUID.randomUUID(), null).expect(200);
            assertThat(changed.json().path("outcome").asString()).isEqualTo("RECIPE_CHANGED");
        }
    }

    @Test
    void separateCompetingActionsCanOnlyDeductOneFullRecipe() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Fixture chicken");
            var pantry = server.pantry("alice");
            var version = server.recipe("alice", "/" + recipe).expect(200).json().path("recipeVersion").asString();
            server.add("alice", "Chicken", "500", "g");
            var result = server.overlap(pantry,
                    () -> server.cook("alice", recipe, pantry, version, UUID.randomUUID(), null),
                    () -> server.cook("alice", recipe, pantry, version, UUID.randomUUID(), null));
            assertThat(result).extracting(response -> response.expect(200).json().path("outcome").asString())
                    .containsExactlyInAnyOrder("APPLIED", "CONFIRMATION_REQUIRED");
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(2);
        }
    }

    @Test
    void cookingAndManualDeductionShareThePantryLock() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Fixture chicken");
            var pantry = server.pantry("alice");
            var version = server.recipe("alice", "/" + recipe).expect(200).json().path("recipeVersion").asString();
            var item = server.add("alice", "Chicken", "500", "g");
            var route = "/stock/" + item.path("id").asString();
            var results = server.overlap(pantry,
                    () -> server.cook("alice", recipe, pantry, version, UUID.randomUUID(), null),
                    () -> server.request("alice", "POST", route + "/deductions", server.deduction(item, "500", "CONSUME")));
            var cookingOutcome = results.getFirst().expect(200).json().path("outcome").asString();
            assertThat(cookingOutcome).isIn("APPLIED", "CONFIRMATION_REQUIRED");
            results.getLast().expect(cookingOutcome.equals("APPLIED") ? 409 : 200);
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(2);
            assertThat(server.ok("alice", "GET", "/stock", null, 200).path("items").size()).isZero();
        }
    }

    @Test
    void rollsBackStockAndReceiptWhenAnAuditInsertFails() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            var recipe = server.publishedRecipe("Fixture chicken");
            var pantry = server.pantry("alice");
            var version = server.recipe("alice", "/" + recipe).expect(200).json().path("recipeVersion").asString();
            server.add("alice", "Chicken", "500", "g");
            server.admin.sql("""
                    CREATE FUNCTION reject_cooking_event() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        RAISE EXCEPTION 'Injected cooking audit failure';
                    END;
                    $$
                    """).update();
            server.admin.sql("""
                    CREATE TRIGGER reject_cooking_event BEFORE INSERT ON pantry_inventory_event
                    FOR EACH ROW WHEN (NEW.source = 'RECIPE_COOKING') EXECUTE FUNCTION reject_cooking_event()
                    """).update();
            var key = UUID.randomUUID();
            server.cook("alice", recipe, pantry, version, key, null).expect(503);
            assertThat(server.ok("alice", "GET", "/stock", null, 200).path("items").get(0)
                    .path("quantity").asString()).isEqualTo("500.000");
            assertThat(server.count("pantry_inventory_event", "alice")).isEqualTo(1);
            assertThat(server.admin.sql("SELECT count(*) FROM pantry_command_receipt WHERE command_id = :key")
                    .param("key", key).query(Long.class).single()).isZero();
            server.admin.sql("DROP TRIGGER reject_cooking_event ON pantry_inventory_event").update();
            assertThat(server.cook("alice", recipe, pantry, version, key, null).expect(200)
                    .json().path("outcome").asString()).isEqualTo("APPLIED");
        }
    }
}
