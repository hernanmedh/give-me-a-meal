package com.givemeameal.recipes.application;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryOwnership;
import com.givemeameal.pantry.application.PantryAvailabilitySnapshot;
import com.givemeameal.recipes.domain.Recipe;
import com.givemeameal.recipes.domain.RecipeAvailability;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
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
        return RecipeAvailability.compare(recipe.ingredients(), stock(actor, ids));
    }

    List<RecipeAvailability.StockAmount> stock(AuthenticatedActor actor, List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        try {
            return ownership.findPantry(actor).map(id -> snapshot.amounts(id, ids)).orElseGet(List::of)
                    .stream().map(row -> new RecipeAvailability.StockAmount(
                            row.ingredientId(), row.unit(), row.quantity())).toList();
        } catch (DataAccessException | TransactionException error) {
            throw new PantryUnavailable(error);
        }
    }

    public static final class PantryUnavailable extends RuntimeException {
        PantryUnavailable(RuntimeException cause) { super(cause); }
    }
}
