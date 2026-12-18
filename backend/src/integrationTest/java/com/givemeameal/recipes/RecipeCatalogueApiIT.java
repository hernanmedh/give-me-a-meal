package com.givemeameal.recipes;

import com.givemeameal.support.PostgresRecipeSupport;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeCatalogueApiIT {
    @Test
    void publishesOnlyApprovedRecipesAndPreservesCuratedContent() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            assertThat(server.recipe(null, "").status()).isEqualTo(401);
            assertThat(server.recipe("alice", "").json().path("items").size()).isZero();

            var last = server.publishedRecipe("zeta");
            var first = server.publishedRecipe("Alpha");
            var hidden = server.publishedRecipe("Hidden");
            server.admin.sql("UPDATE recipe SET published = false WHERE id = :id").param("id", hidden).update();

            var items = server.recipe("alice", "").json().path("items");
            assertThat(items.size()).isEqualTo(2);
            assertThat(items.get(0).path("id").asString()).isEqualTo(first.toString());
            assertThat(items.get(1).path("id").asString()).isEqualTo(last.toString());
            var detail = server.recipe("alice", "/" + first).json();
            assertThat(detail.path("servings").asInt()).isEqualTo(2);
            assertThat(detail.path("ingredients").get(0).path("quantity").asString()).isEqualTo("500.000");
            assertThat(detail.path("steps").get(0).path("instruction").asString()).isEqualTo("Cook the chicken.");
            assertThat(server.recipe("alice", "/" + hidden).status()).isEqualTo(404);
            assertThat(server.recipe("alice", "/" + UUID.randomUUID()).status()).isEqualTo(404);
            assertThat(server.recipe("alice", "/malformed").status()).isEqualTo(400);
            assertThat(server.admin.sql("SELECT count(*) FROM pantry_owner").query(Long.class).single()).isZero();
        }
    }
}
