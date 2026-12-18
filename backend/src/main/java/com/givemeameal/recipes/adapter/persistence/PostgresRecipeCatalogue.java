package com.givemeameal.recipes.adapter.persistence;

import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.recipes.domain.Recipe;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
class PostgresRecipeCatalogue implements RecipeCatalogue {
    private final JdbcClient jdbc;

    PostgresRecipeCatalogue(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Recipe.Summary> listPublished() {
        return jdbc.sql("SELECT id, title, servings FROM recipe WHERE published ORDER BY lower(title), id")
                .query(Recipe.Summary.class).list();
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Recipe> findPublished(UUID id) {
        return jdbc.sql("SELECT id, title, servings FROM recipe WHERE published AND id = :id")
                .param("id", id).query(Recipe.Summary.class).optional().map(summary -> {
                    var ingredients = jdbc.sql("""
                            SELECT i.id AS ingredient_id, i.display_name AS name, r.quantity, r.unit
                            FROM recipe_requirement r JOIN ingredient i ON i.id = r.ingredient_id
                            WHERE r.recipe_id = :id ORDER BY r.position
                            """).param("id", id).query(Recipe.Requirement.class).list();
                    var steps = jdbc.sql("""
                            SELECT position, instruction FROM recipe_step WHERE recipe_id = :id ORDER BY position
                            """).param("id", id).query(Recipe.Step.class).list();
                    return new Recipe(id, summary.title(), summary.servings(), ingredients, steps);
                });
    }
}
