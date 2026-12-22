package com.givemeameal.recipes.application;

import com.givemeameal.recipes.domain.Recipe;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

public record ReviewedRecipe(UUID id, String title, int servings, List<Recipe.Requirement> requirements) {
    public ReviewedRecipe {
        requirements = requirements.stream().sorted(Comparator.comparing(Recipe.Requirement::ingredientId)).toList();
    }

    public static ReviewedRecipe from(Recipe recipe) {
        return new ReviewedRecipe(recipe.id(), recipe.title(), recipe.servings(), recipe.ingredients());
    }

    public String version() {
        var canonical = new StringBuilder().append(id).append('/').append(servings);
        for (var item : requirements) {
            canonical.append('/').append(item.ingredientId()).append(':')
                    .append(item.unit()).append(':').append(item.quantity().toPlainString());
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
