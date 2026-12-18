package com.givemeameal.ingredients.adapter.persistence;

import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.ingredients.application.IngredientStore;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PostgresIngredientStore implements IngredientStore {
    private final JdbcClient jdbc;

    PostgresIngredientStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Ingredient> findByName(UUID pantryId, String normalizedName) {
        return jdbc.sql("""
                SELECT i.id, i.display_name
                FROM ingredient i
                WHERE (i.pantry_id IS NULL OR i.pantry_id = :pantryId)
                  AND (i.normalized_name = :name OR EXISTS (
                      SELECT 1 FROM ingredient_alias a
                      WHERE a.ingredient_id = i.id AND a.normalized_name = :name
                  ))
                ORDER BY i.display_name, i.id
                """)
                .param("pantryId", pantryId).param("name", normalizedName)
                .query((row, index) -> new Ingredient(row.getObject("id", UUID.class),
                        row.getString("display_name"))).list();
    }

    @Override
    public Optional<Ingredient> findVisible(UUID pantryId, UUID id) {
        return jdbc.sql("""
                SELECT id, display_name FROM ingredient
                WHERE id = :id AND (pantry_id IS NULL OR pantry_id = :pantryId)
                """)
                .param("id", id).param("pantryId", pantryId)
                .query((row, index) -> new Ingredient(row.getObject("id", UUID.class), row.getString("display_name")))
                .optional();
    }

    @Override
    public Ingredient insertPrivate(UUID pantryId, String displayName, String normalizedName) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO ingredient (id, pantry_id, display_name, normalized_name)
                VALUES (:id, :pantryId, :displayName, :normalizedName)
                """)
                .param("id", id).param("pantryId", Objects.requireNonNull(pantryId))
                .param("displayName", displayName).param("normalizedName", normalizedName).update();
        return new Ingredient(id, displayName);
    }
}
