package com.givemeameal.support;

import java.util.UUID;
import java.util.LinkedHashMap;

public class PostgresRecipeSupport extends PostgresPantrySupport {
    public void hidePublishedRecipes() {
        admin.sql("UPDATE recipe SET published = false WHERE published").update();
    }

    public Response recipe(String owner, String suffix) {
        return requestEndpoint(owner == null ? null : token(owner), "GET", "/v1/recipes" + suffix, null, UUID.randomUUID());
    }

    public Response cook(String owner, UUID recipe, UUID pantry, String version, UUID key, UUID confirmationOf) {
        var body = new LinkedHashMap<String, Object>();
        body.put("pantryScope", pantry);
        body.put("recipeVersion", version);
        body.put("confirmationOf", confirmationOf);
        return requestEndpoint(token(owner), "POST", "/v1/recipes/" + recipe + "/cooking-actions", body, key);
    }

    public UUID publishedRecipe(String title) {
        UUID id = UUID.randomUUID();
        admin.sql("""
                INSERT INTO recipe (id, title, servings, source_reference, permission_reference, published)
                VALUES (:id, :title, 2, 'Synthetic fixture', 'Test only', true)
                """).param("id", id).param("title", title).update();
        admin.sql("""
                INSERT INTO recipe_requirement (recipe_id, ingredient_id, position, quantity, unit)
                SELECT :id, id, 1, 500.000, 'g' FROM ingredient WHERE normalized_name = 'chicken' AND pantry_id IS NULL
                """).param("id", id).update();
        admin.sql("INSERT INTO recipe_step VALUES (:id, 1, 'Cook the chicken.')").param("id", id).update();
        return id;
    }
}
