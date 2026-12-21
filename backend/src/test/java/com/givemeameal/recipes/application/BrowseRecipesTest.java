package com.givemeameal.recipes.application;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.recipes.domain.Recipe;
import com.givemeameal.recipes.domain.RecipeAvailability;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BrowseRecipesTest {
    @Test
    void ranksCookableRecipesThenShortagesAndLeavesZeroMatchesLast() {
        var stocked = UUID.randomUUID();
        var absent = UUID.randomUUID();
        var alsoAbsent = UUID.randomUUID();
        var catalogue = mock(RecipeCatalogue.class);
        var comparison = mock(CompareRecipeAvailability.class);
        var actor = new AuthenticatedActor("https://issuer.example", "cook");
        when(catalogue.listPublished()).thenReturn(List.of(
                candidate("A no match", requirement(absent, 1)),
                candidate("B two shortages", requirement(stocked, 2), requirement(absent, 1)),
                candidate("C three shortages", requirement(stocked, 2), requirement(absent, 1), requirement(alsoAbsent, 1)),
                candidate("D missing one", requirement(stocked, 1), requirement(absent, 1)),
                candidate("E partly covered", requirement(stocked, 2)),
                candidate("F ready", requirement(stocked, 1))));
        when(comparison.stock(eq(actor), anyList())).thenReturn(List.of(
                new RecipeAvailability.StockAmount(stocked, "count", BigDecimal.ONE)));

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
