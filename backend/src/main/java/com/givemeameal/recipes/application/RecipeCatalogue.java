package com.givemeameal.recipes.application;

import com.givemeameal.recipes.domain.Recipe;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecipeCatalogue {
    List<Recipe.Summary> listPublished();
    Optional<Recipe> findPublished(UUID id);
}
