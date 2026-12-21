package com.givemeameal.recipes.adapter.persistence;

import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.recipes.domain.Recipe;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
    public List<Candidate> listPublished() {
        var candidates = new LinkedHashMap<Recipe.Summary, List<Recipe.Requirement>>();
        jdbc.sql("""
                SELECT r.id, r.title, r.servings, i.id AS ingredient_id, i.display_name, q.quantity, q.unit
                FROM recipe r JOIN recipe_requirement q ON q.recipe_id = r.id
                JOIN ingredient i ON i.id = q.ingredient_id
                WHERE r.published ORDER BY lower(r.title), r.id, q.position
                """).query((rs, row) -> {
                    var summary = new Recipe.Summary(rs.getObject("id", UUID.class), rs.getString("title"),
                            rs.getInt("servings"));
                    return new Candidate(summary, List.of(new Recipe.Requirement(rs.getObject("ingredient_id", UUID.class),
                            rs.getString("display_name"), rs.getBigDecimal("quantity"), rs.getString("unit"))));
                }).list().forEach(row -> candidates.computeIfAbsent(row.summary(), key -> new ArrayList<>())
                        .addAll(row.requirements()));
        return candidates.entrySet().stream().map(entry -> new Candidate(entry.getKey(), List.copyOf(entry.getValue()))).toList();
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
