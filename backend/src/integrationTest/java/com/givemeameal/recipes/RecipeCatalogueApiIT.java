package com.givemeameal.recipes;

import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.support.PostgresRecipeSupport;
import jakarta.persistence.EntityManagerFactory;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeCatalogueApiIT {
    @Test
    void publishesOnlyApprovedRecipesAndPreservesCuratedContent() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            verifyCatalogueFetchPlan(server);
            server.hidePublishedRecipes();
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
            server.admin.sql("""
                    INSERT INTO recipe_requirement (recipe_id, ingredient_id, position, quantity, unit)
                    SELECT :recipeId, id, 2, 1, 'count'
                    FROM ingredient WHERE normalized_name = 'avocado' AND pantry_id IS NULL
                    """).param("recipeId", first).update();
            server.admin.sql("""
                    INSERT INTO recipe_step (recipe_id, position, instruction)
                    VALUES (:recipeId, 2, 'Serve with avocado.')
                    """).param("recipeId", first).update();
            var detail = server.recipe("alice", "/" + first).json();
            assertThat(detail.path("servings").asInt()).isEqualTo(2);
            assertThat(detail.path("ingredients").get(0).path("quantity").asString()).isEqualTo("500.000");
            assertThat(detail.path("ingredients").get(0).path("name").asString()).isEqualTo("Chicken");
            assertThat(detail.path("ingredients").get(1).path("name").asString()).isEqualTo("Avocado");
            assertThat(detail.path("steps").get(0).path("instruction").asString()).isEqualTo("Cook the chicken.");
            assertThat(detail.path("steps").get(1).path("instruction").asString()).isEqualTo("Serve with avocado.");
            assertThat(server.recipe("alice", "/" + hidden).status()).isEqualTo(404);
            assertThat(server.recipe("alice", "/" + UUID.randomUUID()).status()).isEqualTo(404);
            assertThat(server.recipe("alice", "/malformed").status()).isEqualTo(400);
            assertThat(server.admin.sql("SELECT count(*) FROM pantry_owner").query(Long.class).single()).isZero();

            server.admin.sql("UPDATE recipe_requirement SET quantity = 600 WHERE recipe_id = :id")
                    .param("id", first).update();
            server.add("alice", "Chicken", "500", "g");
            var ready = server.recipe("alice", "").expect(200);
            assertThat(ready.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(ready.json().path("items").get(0).path("id").asString()).isEqualTo(last.toString());
            assertThat(ready.json().path("items").get(0).path("canMake").asBoolean()).isTrue();
            assertThat(ready.json().path("items").get(1).path("canMake").asBoolean()).isFalse();
            assertThat(server.recipe("bob", "").expect(200).json().path("items").get(0).path("id").asString())
                    .isEqualTo(last.toString());
            server.admin.sql("REVOKE SELECT ON pantry_stock FROM pantry_runtime").update();
            assertThat(server.recipe("alice", "").expect(200).json().path("items").get(0).path("canMake").isNull())
                    .isTrue();
        }
    }

    private void verifyCatalogueFetchPlan(PostgresRecipeSupport server) {
        var catalogue = server.app.getBean(RecipeCatalogue.class);
        var statistics = server.app.getBean(EntityManagerFactory.class)
                .unwrap(SessionFactory.class).getStatistics();
        boolean previouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            long before = statistics.getPrepareStatementCount();
            var candidates = catalogue.listPublished();
            assertThat(candidates).hasSize(5);
            assertThat(statistics.getPrepareStatementCount() - before)
                    .as("Listing loads the recipes and requirements in one statement").isEqualTo(1);

            before = statistics.getPrepareStatementCount();
            var recipe = catalogue.findPublished(candidates.getFirst().summary().id()).orElseThrow();
            assertThat(recipe.steps()).isNotEmpty();
            assertThat(statistics.getPrepareStatementCount() - before)
                    .as("Details load requirements and steps separately").isEqualTo(2);
        } finally {
            statistics.setStatisticsEnabled(previouslyEnabled);
        }
    }
}
