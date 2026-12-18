package com.givemeameal.ingredients.application;

import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IngredientStore {
    List<Ingredient> findByName(UUID pantryId, String normalizedName);
    Optional<Ingredient> findVisible(UUID pantryId, UUID id);
    Ingredient insertPrivate(UUID pantryId, String displayName, String normalizedName);
}
