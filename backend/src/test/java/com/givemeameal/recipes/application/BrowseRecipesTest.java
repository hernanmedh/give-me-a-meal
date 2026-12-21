package com.givemeameal.recipes.application;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryOwnership;
import com.givemeameal.pantry.application.PantryAvailabilitySnapshot;
import com.givemeameal.recipes.domain.Recipe;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class BrowseRecipesTest {
    @Test
    void ranksCookableRecipesThenShortagesAndLeavesZeroMatchesLast() {
        var stocked = UUID.randomUUID();
        var absent = UUID.randomUUID();
        var alsoAbsent = UUID.randomUUID();
        var actor = new AuthenticatedActor("https://issuer.example", "cook");
        var pantryId = UUID.randomUUID();
        var ownership = mock(PantryOwnership.class, call -> {
            if (!call.getMethod().getName().equals("findPantry")) {
                throw new AssertionError("Unexpected ownership call: " + call.getMethod().getName());
            }
            assertThat(call.<AuthenticatedActor>getArgument(0)).isEqualTo(actor);
            return Optional.of(pantryId);
        });
        var comparison = new CompareRecipeAvailability(ownership, (pantry, ingredients) -> List.of(
                new PantryAvailabilitySnapshot.Amount(stocked, "count", BigDecimal.ONE)));
        var candidates = List.of(
                candidate("A no match", requirement(absent, 1)),
                candidate("B two shortages", requirement(stocked, 2), requirement(absent, 1)),
                candidate("C three shortages", requirement(stocked, 2), requirement(absent, 1), requirement(alsoAbsent, 1)),
                candidate("D missing one", requirement(stocked, 1), requirement(absent, 1)),
                candidate("E partly covered", requirement(stocked, 2)),
                candidate("F ready", requirement(stocked, 1)));
        var catalogue = mock(RecipeCatalogue.class, call -> {
            if (!call.getMethod().getName().equals("listPublished")) {
                throw new AssertionError("Browsing must not load individual recipe details");
            }
            return candidates;
        });

        assertThat(new BrowseRecipes(catalogue, comparison).list(actor))
                .extracting(item -> item.recipe().title())
                .containsExactly("F ready", "E partly covered", "D missing one",
                        "B two shortages", "C three shortages", "A no match");
    }

    private static RecipeCatalogue.Candidate candidate(String title, Recipe.Requirement... requirements) {
        return new RecipeCatalogue.Candidate(new Recipe.Summary(UUID.randomUUID(), title, 2), List.of(requirements));
    }

    private static Recipe.Requirement requirement(UUID id, int quantity) {
        return new Recipe.Requirement(id, "Ingredient", BigDecimal.valueOf(quantity), "count");
    }
}
