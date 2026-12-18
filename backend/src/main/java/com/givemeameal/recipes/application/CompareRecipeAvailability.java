package com.givemeameal.recipes.application;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryOwnership;
import com.givemeameal.pantry.application.PantryAvailabilitySnapshot;
import com.givemeameal.recipes.domain.Recipe;
import com.givemeameal.recipes.domain.RecipeAvailability;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class CompareRecipeAvailability {
    private final PantryOwnership ownership;
    private final PantryAvailabilitySnapshot snapshot;

    public CompareRecipeAvailability(PantryOwnership ownership, PantryAvailabilitySnapshot snapshot) {
        this.ownership = ownership;
        this.snapshot = snapshot;
    }

    public List<RecipeAvailability.Item> compare(AuthenticatedActor actor, Recipe recipe) {
        var ids = recipe.ingredients().stream().map(Recipe.Requirement::ingredientId).toList();
        var amounts = ownership.findPantry(actor).map(id -> snapshot.amounts(id, ids)).orElseGet(List::of);
        var stock = amounts.stream().map(row ->
                new RecipeAvailability.StockAmount(row.ingredientId(), row.unit(), row.quantity())).toList();
        return RecipeAvailability.compare(recipe.ingredients(), stock);
    }
}
