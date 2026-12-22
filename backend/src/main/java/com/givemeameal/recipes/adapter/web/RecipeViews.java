package com.givemeameal.recipes.adapter.web;

import com.givemeameal.recipes.application.BrowseRecipes;
import com.givemeameal.recipes.application.CompareRecipeAvailability.Comparison;
import com.givemeameal.recipes.application.ReviewedRecipe;
import com.givemeameal.recipes.domain.Recipe;
import com.givemeameal.recipes.domain.RecipeAvailability;
import java.util.List;
import java.util.UUID;

final class RecipeViews {
    private RecipeViews() {}

    record CatalogueView(List<SummaryView> items) {}
    record SummaryView(UUID id, String title, int servings, Boolean canMake) {
        static SummaryView from(BrowseRecipes.Item item) {
            var recipe = item.recipe();
            return new SummaryView(recipe.id(), recipe.title(), recipe.servings(), item.canMake());
        }
    }
    record DetailView(UUID id, String title, int servings, List<IngredientView> ingredients, List<Recipe.Step> steps,
                      String recipeVersion) {
        static DetailView from(Recipe recipe) {
            var ingredients = recipe.ingredients().stream()
                    .map(item -> new IngredientView(item.ingredientId(), item.name(), item.quantity().toPlainString(), item.unit()))
                    .toList();
            return new DetailView(recipe.id(), recipe.title(), recipe.servings(), ingredients, recipe.steps(),
                    ReviewedRecipe.from(recipe).version());
        }
    }
    record IngredientView(UUID ingredientId, String name, String quantity, String unit) {}
    record AvailabilityView(UUID recipeId, List<AvailabilityItemView> items, String recipeVersion, UUID pantryScope) {
        static AvailabilityView from(UUID recipeId, Comparison comparison) {
            var items = comparison.items().stream().map(AvailabilityItemView::from).toList();
            return new AvailabilityView(recipeId, items, comparison.recipeVersion(), comparison.pantryScope());
        }
    }
    record AvailabilityItemView(UUID ingredientId, RecipeAvailability.Status status, String requiredQuantity,
                                String shortageQuantity, String unit, boolean otherUnitStockPresent) {
        static AvailabilityItemView from(RecipeAvailability.Item item) {
            return new AvailabilityItemView(item.ingredientId(), item.status(), item.requiredQuantity().toPlainString(),
                    item.shortageQuantity().toPlainString(), item.unit(), item.otherUnitStockPresent());
        }
    }
}
