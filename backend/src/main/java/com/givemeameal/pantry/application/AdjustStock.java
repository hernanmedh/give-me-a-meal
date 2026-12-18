package com.givemeameal.pantry.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.pantry.application.PantryCommandExecutor.PantryNotFound;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockAdjustment;
import com.givemeameal.pantry.domain.StockAdjustment.Change;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class AdjustStock {
    private final IngredientCatalog ingredients;
    private final StockStore stock;
    private final Clock clock;

    public AdjustStock(IngredientCatalog ingredients, StockStore stock, Clock clock) {
        this.ingredients = ingredients;
        this.stock = stock;
        this.clock = clock;
    }

    public Result deduct(OwnedPantry pantry, UUID id, Key reviewedKey, Unit unit, Quantity amount, Deduction operation) {
        StockEntry current = activeEntry(pantry, id);
        var change = new StockMutations(stock).deduct(pantry.pantryId(), current, reviewedKey, unit, amount);
        return recordBalance(pantry, change, operation.name());
    }

    public Result set(OwnedPantry pantry, UUID id, long revision, Unit unit, Quantity balance) {
        StockEntry current = activeEntry(pantry, id);
        return applyBalance(pantry, StockAdjustment.set(current, revision, unit, balance), "SET");
    }

    public Result correct(OwnedPantry pantry, UUID id, long revision, CorrectionPatch patch) {
        StockEntry current = activeEntry(pantry, id);
        if (current.revision() != revision) {
            throw new StockAdjustment.Rejected("STALE_REVISION", current);
        }

        Key old = current.key();
        Ingredient ingredient = patch.ingredientId() == null ? new Ingredient(old.ingredientId(), current.ingredientName())
                : ingredients.findVisible(pantry.pantryId(), patch.ingredientId()).orElseThrow(PantryNotFound::new);
        var key = new Key(ingredient.id(), patch.unit() == null ? old.unit() : patch.unit(),
                patch.changeLocation() ? patch.location() : old.location(),
                patch.changeExpiryDate() ? patch.expiryDate() : old.expiryDate());
        StockEntry match = stock.findMatch(pantry.pantryId(), key).orElse(null);
        var planned = StockAdjustment.correct(current, revision, key, ingredient.name(), patch.quantity(), match);
        var now = clock.instant();
        var groupId = UUID.randomUUID();
        Change correction = planned.correction();
        Change merge = planned.mergeTarget();
        if (merge == null) {
            stock.updateKeyAndBalance(pantry.pantryId(), correction.after());
            UUID event = append(pantry, "CORRECT", groupId, current.id(), correction, null, now);
            return result(pantry, correction.after(), List.of(event), null, now);
        }

        UUID targetId = merge.after().id();
        stock.retire(pantry.pantryId(), current.id(), targetId);
        stock.updateBalance(pantry.pantryId(), merge.after());
        UUID corrected = append(pantry, "CORRECT", groupId, current.id(), correction, null, now);
        UUID merged = append(pantry, "MERGE", groupId, current.id(), merge, targetId, now);
        return result(pantry, merge.after(), List.of(corrected, merged), current.id(), now);
    }

    private Result applyBalance(OwnedPantry pantry, Change change, String action) {
        stock.updateBalance(pantry.pantryId(), change.after());
        return recordBalance(pantry, change, action);
    }

    private Result recordBalance(OwnedPantry pantry, Change change, String action) {
        Instant now = clock.instant();
        UUID event = append(pantry, action, UUID.randomUUID(), change.after().id(), change, null, now);
        return result(pantry, change.after(), List.of(event), null, now);
    }

    private UUID append(OwnedPantry pantry, String action, UUID groupId, UUID originalId,
                        Change change, UUID mergeTargetId, Instant occurredAt) {
        return stock.appendAdjustment(pantry.pantryId(), pantry.ownerId(),
                new StockStore.AdjustmentEvent(action, groupId, originalId, change, mergeTargetId, occurredAt));
    }

    private Result result(OwnedPantry pantry, StockEntry entry, List<UUID> events, UUID mergedFrom, Instant now) {
        return new Result(entry, events, mergedFrom, now.atZone(stock.pantryZone(pantry.pantryId())).toLocalDate());
    }

    public StockEntry activeEntry(OwnedPantry pantry, UUID id) {
        return stock.findActiveById(pantry.pantryId(), id).orElseGet(() -> {
            var survivor = stock.findSurvivingId(pantry.pantryId(), id);
            if (survivor.isPresent()) {
                throw new EntryMerged(id, survivor.get());
            }
            throw new PantryNotFound();
        });
    }

    public enum Deduction { CONSUME, DISCARD }

    public record CorrectionPatch(UUID ingredientId, Unit unit, Quantity quantity, boolean changeLocation,
                                  Location location, boolean changeExpiryDate, LocalDate expiryDate) {}

    public record Result(StockEntry stock, List<UUID> eventIds, UUID mergedFromStockId, LocalDate pantryDate) {}

    public static final class EntryMerged extends RuntimeException {
        private final UUID requestedId;
        private final UUID survivingId;
        EntryMerged(UUID requestedId, UUID survivingId) {
            this.requestedId = requestedId;
            this.survivingId = survivingId;
        }
        public UUID requestedId() { return requestedId; }
        public UUID survivingId() { return survivingId; }
    }
}
