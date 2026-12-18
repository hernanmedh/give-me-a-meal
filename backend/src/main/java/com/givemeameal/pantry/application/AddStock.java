package com.givemeameal.pantry.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.ingredients.application.IngredientCatalog.Resolution;
import com.givemeameal.ingredients.application.IngredientCatalog.Status;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class AddStock {
    private final IngredientCatalog ingredients;
    private final StockStore stock;
    private final Clock clock;

    public AddStock(IngredientCatalog ingredients, StockStore stock, Clock clock) {
        this.ingredients = ingredients;
        this.stock = stock;
        this.clock = clock;
    }

    // The caller executes this operation inside the owner-scoped command transaction.
    public Result execute(OwnedPantry pantry, UUID ingredientId, String ingredientName, Quantity quantity,
                          Unit unit, Location location, LocalDate expiryDate) {
        quantity.requirePositive();
        Ingredient ingredient = resolve(pantry.pantryId(), ingredientId, ingredientName);
        var key = new Key(ingredient.id(), unit, location, expiryDate);
        var change = new StockMutations(stock).add(pantry.pantryId(), key, ingredient.name(), quantity);
        var before = change.before();
        var after = change.after();
        var now = clock.instant();
        UUID event = stock.appendAddition(pantry.pantryId(), pantry.ownerId(), before, after, quantity, now);
        return new Result(before == null, after, event, now.atZone(stock.pantryZone(pantry.pantryId())).toLocalDate());
    }

    private Ingredient resolve(UUID pantryId, UUID id, String name) {
        if (id != null) {
            return ingredients.findVisible(pantryId, id).orElseThrow(
                    PantryCommandExecutor.PantryNotFound::new);
        }
        var resolution = ingredients.resolve(pantryId, name);
        if (resolution.status() != Status.MATCHED) {
            throw new IngredientResolutionRequired(resolution);
        }
        return resolution.candidates().getFirst();
    }

    public record Result(boolean created, StockEntry stock, UUID eventId, LocalDate pantryDate) {}

    public static final class IngredientResolutionRequired extends RuntimeException {
        private final Resolution resolution;
        IngredientResolutionRequired(Resolution resolution) {
            this.resolution = resolution;
        }
        public String code() {
            return "INGREDIENT_" + resolution.status().name();
        }
        public List<Ingredient> candidates() {
            return resolution.candidates();
        }
    }
}
