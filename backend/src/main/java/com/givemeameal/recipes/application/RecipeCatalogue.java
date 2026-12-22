package com.givemeameal.recipes.application;

import com.givemeameal.recipes.domain.Recipe;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecipeCatalogue {
    List<Candidate> listPublished();
    Optional<Recipe> findPublished(UUID id);
    Optional<ReviewedRecipe> findReviewed(UUID id);

    record Candidate(Recipe.Summary summary, List<Recipe.Requirement> requirements) {
        public Candidate {
            requirements = List.copyOf(requirements);
        }
    }
}
