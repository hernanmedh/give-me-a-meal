package com.givemeameal.recipes;

import com.givemeameal.support.PostgresRecipeSupport;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecipePublicationIT {
    @Test
    void upgradesThePantrySchemaAndPublishesOnlyTheApprovedLaunchRecipes() {
        try (var postgres = new PostgreSQLContainer("postgres:17")) {
            postgres.start();
            var data = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            Flyway.configure().dataSource(data).target("6").load().migrate();
            var jdbc = JdbcClient.create(data);
            var priorIngredients = jdbc.sql("SELECT count(*) FROM ingredient").query(Long.class).single();
            Flyway.configure().dataSource(data).target("8").load().migrate();
            assertThat(jdbc.sql("SELECT count(*) FROM recipe WHERE published").query(Long.class).single()).isZero();
            jdbc.sql("""
                    INSERT INTO recipe (id, title, servings, source_reference)
                    VALUES (gen_random_uuid(), 'Unapproved fixture', 2, 'Synthetic fixture')
                    """).update();
            Flyway.configure().dataSource(data).target("9").load().migrate();
            jdbc.sql("""
                    WITH owner AS (
                        INSERT INTO pantry_owner (id, issuer, subject)
                        VALUES (gen_random_uuid(), 'fixture', 'existing-owner') RETURNING id
                    ), pantry AS (
                        INSERT INTO pantry (id, owner_id)
                        SELECT gen_random_uuid(), id FROM owner RETURNING id, owner_id
                    ), stock AS (
                        INSERT INTO pantry_stock (pantry_id, id, ingredient_id, unit, location, quantity, revision)
                        SELECT pantry.id, gen_random_uuid(), ingredient.id, 'g', 'REFRIGERATOR', 500, 1
                        FROM pantry CROSS JOIN ingredient WHERE normalized_name = 'chicken' AND ingredient.pantry_id IS NULL
                        RETURNING pantry_id, id
                    )
                    INSERT INTO pantry_inventory_event (pantry_id, id, original_stock_id, operation_group_id,
                        action, actor_id, source, occurred_at, after_snapshot)
                    SELECT pantry.id, gen_random_uuid(), stock.id, gen_random_uuid(), 'ADD',
                        pantry.owner_id, 'MANUAL', CURRENT_TIMESTAMP, '{}'::jsonb
                    FROM pantry JOIN stock ON stock.pantry_id = pantry.id
                    """).update();
            Flyway.configure().dataSource(data).load().migrate();
            assertThat(jdbc.sql("""
                    SELECT count(*) FROM pantry_inventory_event
                    WHERE source = 'MANUAL' AND recipe_id IS NULL AND recipe_title IS NULL
                    """).query(Long.class).single()).isEqualTo(1);
            assertThat(jdbc.sql("SELECT count(*) FROM ingredient").query(Long.class).single()).isEqualTo(priorIngredients);
            assertThat(jdbc.sql("SELECT count(*) FROM recipe").query(Long.class).single()).isGreaterThanOrEqualTo(5);
            assertThat(jdbc.sql("SELECT count(*) FROM recipe WHERE published").query(Long.class).single()).isEqualTo(5);
            assertThat(jdbc.sql("SELECT published FROM recipe WHERE title = 'Unapproved fixture'")
                    .query(Boolean.class).single()).isFalse();
        }
    }

    @Test
    void launchCatalogueIsReadableAndRuntimeCannotPublishRecipes() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            assertThat(server.runtime.sql("SELECT count(*) FROM recipe").query(Long.class).single()).isGreaterThanOrEqualTo(5);
            var items = server.recipe("cook", "").expect(200).json().path("items");
            assertThat(items.size()).isEqualTo(5);
            for (var item : items) {
                var detail = server.recipe("cook", "/" + item.path("id").asString()).expect(200).json();
                assertThat(detail.path("servings").asInt()).isEqualTo(2);
                assertThat(detail.path("ingredients").size()).isPositive();
                assertThat(detail.path("steps").size()).isPositive();
            }
            assertThat(server.runtime.sql("""
                    SELECT count(*) FROM recipe WHERE published
                      AND permission_reference LIKE 'Maintainer approval by hernanmedh%'
                    """).query(Long.class).single()).isEqualTo(5);
            assertThat(server.runtime.sql("""
                    SELECT count(*) FROM recipe r
                    WHERE NOT EXISTS (SELECT 1 FROM recipe_requirement req WHERE req.recipe_id = r.id)
                       OR NOT EXISTS (SELECT 1 FROM recipe_step s WHERE s.recipe_id = r.id)
                    """).query(Long.class).single()).isZero();
            assertThatThrownBy(() -> server.runtime.sql("UPDATE recipe SET published = true").update())
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> server.admin.sql("UPDATE recipe SET permission_reference = NULL WHERE published").update())
                    .isInstanceOf(DataAccessException.class);
            var pantryId = server.pantry("cook");
            var ingredientId = java.util.UUID.randomUUID();
            server.admin.sql("""
                    INSERT INTO ingredient (id, pantry_id, display_name, normalized_name)
                    VALUES (:ingredient, :pantry, 'Private chicken', 'private chicken')
                    """).param("ingredient", ingredientId).param("pantry", pantryId).update();
            var recipeId = server.publishedRecipe("Fixture recipe");
            assertThatThrownBy(() -> server.admin.sql("""
                    INSERT INTO recipe_requirement VALUES (:recipe, :ingredient, 2, 1, 'count')
                    """).param("recipe", recipeId).param("ingredient", ingredientId).update())
                    .isInstanceOf(DataAccessException.class);
        }
    }
}
