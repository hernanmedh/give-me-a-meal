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
    void upgradesThePantrySchemaWithoutPublishingDraftRecipes() {
        try (var postgres = new PostgreSQLContainer("postgres:17")) {
            postgres.start();
            var data = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            Flyway.configure().dataSource(data).target("6").load().migrate();
            var jdbc = JdbcClient.create(data);
            var priorIngredients = jdbc.sql("SELECT count(*) FROM ingredient").query(Long.class).single();
            Flyway.configure().dataSource(data).load().migrate();
            assertThat(jdbc.sql("SELECT count(*) FROM ingredient").query(Long.class).single()).isEqualTo(priorIngredients);
            assertThat(jdbc.sql("SELECT count(*) FROM recipe").query(Long.class).single()).isGreaterThanOrEqualTo(5);
            assertThat(jdbc.sql("SELECT count(*) FROM recipe WHERE published").query(Long.class).single()).isZero();
        }
    }

    @Test
    void draftSeedIsCompleteAndRuntimeCannotPublishIt() throws Exception {
        try (var server = new PostgresRecipeSupport()) {
            server.start();
            assertThat(server.runtime.sql("SELECT count(*) FROM recipe").query(Long.class).single()).isGreaterThanOrEqualTo(5);
            assertThat(server.runtime.sql("SELECT count(*) FROM recipe WHERE published").query(Long.class).single()).isZero();
            assertThat(server.runtime.sql("""
                    SELECT count(*) FROM recipe r
                    WHERE NOT EXISTS (SELECT 1 FROM recipe_requirement req WHERE req.recipe_id = r.id)
                       OR NOT EXISTS (SELECT 1 FROM recipe_step s WHERE s.recipe_id = r.id)
                    """).query(Long.class).single()).isZero();
            assertThatThrownBy(() -> server.runtime.sql("UPDATE recipe SET published = true").update())
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> server.admin.sql("UPDATE recipe SET published = true").update())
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
