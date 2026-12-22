package com.givemeameal.recipes.application;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryOwnership;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.application.PantryCommandExecutor;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import com.givemeameal.pantry.application.PantryCommandStore;
import com.givemeameal.pantry.application.StockMutations;
import com.givemeameal.pantry.application.StockStore;
import com.givemeameal.pantry.domain.CookingStockAllocation;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class RecordRecipeCooking {
    private final PantryOwnership ownership;
    private final PantryCommandExecutor commands;
    private final PantryCommandStore receipts;
    private final RecipeCatalogue catalogue;
    private final StockStore stock;
    private final Clock clock;
    private final ObjectMapper json;

    public CommandResponse execute(AuthenticatedActor actor, UUID recipeId, UUID key, Request request, byte[] fingerprint) {
        var pantry = ownership.findOwnedPantry(actor).filter(owned -> owned.pantryId().equals(request.pantryScope()))
                .orElseThrow(ScopeMismatch::new);
        return commands.execute(pantry, key, fingerprint,
                () -> new CommandResponse(200, json.writeValueAsString(record(pantry, recipeId, key, request))));
    }

    private Result record(OwnedPantry pantry, UUID recipeId, UUID key, Request request) {
        var preview = request.confirmationOf() == null ? null : preview(pantry, recipeId, key, request);
        var reviewed = catalogue.findReviewed(recipeId).filter(recipe -> recipe.version().equals(request.recipeVersion()));
        if (reviewed.isEmpty()) {
            return new Result("RECIPE_CHANGED", key, recipeId, request.recipeVersion(), null, null, null, List.of(), List.of());
        }

        var recipe = reviewed.get();
        var requirements = recipe.requirements().stream().map(item -> new CookingStockAllocation.Requirement(
                item.ingredientId(), Unit.valueOf(item.unit()), new Quantity(item.quantity()))).toList();
        var now = clock.instant();
        var today = LocalDate.ofInstant(now, stock.pantryZone(pantry.pantryId()));
        var entries = stock.cookingEntries(pantry.pantryId(),
                requirements.stream().map(CookingStockAllocation.Requirement::ingredientId).toList(), today);
        var allocation = CookingStockAllocation.plan(requirements, entries, today);
        if (preview == null ? allocation.hasShortage() : !preview.totals().equals(allocation.totals())) {
            return new Result("CONFIRMATION_REQUIRED", key, recipeId, request.recipeVersion(), UUID.randomUUID(),
                    recipe.servings(), null, allocation.totals(), List.of());
        }

        var deductions = new ArrayList<Deduction>();
        var mutations = new StockMutations(stock);
        for (var portion : allocation.portions()) {
            var entry = portion.entry();
            var change = mutations.deduct(pantry.pantryId(), entry, entry.key(), entry.key().unit(), portion.quantity());
            var eventId = stock.appendCookingChange(pantry.pantryId(), pantry.ownerId(), key,
                    recipeId, recipe.title(), change, now);
            deductions.add(new Deduction(entry.id(), eventId, entry.key().ingredientId(),
                    portion.quantity().decimal(), entry.key().unit().name()));
        }
        return new Result("APPLIED", key, recipeId, request.recipeVersion(), null, recipe.servings(), now,
                allocation.totals(), List.copyOf(deductions));
    }

    private Result preview(OwnedPantry pantry, UUID recipeId, UUID key, Request request) {
        var receipt = receipts.find(pantry.pantryId(), request.confirmationOf()).orElseThrow(InvalidConfirmation::new);
        var response = json.readTree(receipt.response().body());
        if (!"CONFIRMATION_REQUIRED".equals(response.path("outcome").asString())
                || !key.toString().equals(response.path("confirmationKey").asString())
                || !recipeId.toString().equals(response.path("recipeId").asString())
                || !request.recipeVersion().equals(response.path("recipeVersion").asString())) {
            throw new InvalidConfirmation();
        }
        return json.treeToValue(response, Result.class);
    }

    public record Request(String recipeVersion, UUID pantryScope, UUID confirmationOf) {}
    public record Result(String outcome, UUID actionId, UUID recipeId, String recipeVersion, UUID confirmationKey,
                         Integer servings, Instant occurredAt, List<CookingStockAllocation.Total> totals,
                         List<Deduction> deductions) {}
    public record Deduction(UUID stockId, UUID eventId, UUID ingredientId, String quantity, String unit) {}
    public static final class ScopeMismatch extends RuntimeException {}
    public static final class InvalidConfirmation extends RuntimeException {}
}
