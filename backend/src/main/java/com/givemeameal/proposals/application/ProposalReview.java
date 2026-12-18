package com.givemeameal.proposals.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.pantry.application.PantryCommandExecutor.PantryNotFound;
import com.givemeameal.pantry.application.StockStore;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import com.givemeameal.proposals.application.ProposalStore.Item;
import com.givemeameal.proposals.application.ProposalStore.Operation;
import com.givemeameal.proposals.application.ProposalStore.Proposal;
import com.givemeameal.proposals.application.ProposalStore.Selection;
import com.givemeameal.proposals.domain.ProposalLifecycle;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ProposalReview {
    private final ProposalStore proposals;
    private final IngredientCatalog ingredients;
    private final StockStore stock;
    private final Clock clock;

    public ProposalReview(ProposalStore proposals, IngredientCatalog ingredients, StockStore stock, Clock clock) {
        this.proposals = proposals;
        this.ingredients = ingredients;
        this.stock = stock;
        this.clock = clock;
    }

    // Mutations are called under the pantry command transaction. Interpretation runs before this call.
    public Proposal create(OwnedPantry pantry, List<DraftItem> drafts) {
        var proposal = new Proposal(UUID.randomUUID(), ProposalLifecycle.create(clock.instant()),
                resolve(pantry.pantryId(), drafts), null);
        proposals.insert(pantry.pantryId(), proposal);
        return proposal;
    }

    public Proposal read(OwnedPantry pantry, UUID id) {
        var proposal = load(pantry, id);
        if (proposal.lifecycle().effectiveState(clock.instant()) == ProposalLifecycle.State.EXPIRED) {
            throw new ProposalLifecycle.Rejected("PROPOSAL_EXPIRED");
        }
        return proposal;
    }

    public Proposal edit(OwnedPantry pantry, UUID id, long revision, List<DraftItem> drafts) {
        var existing = load(pantry, id);
        var lifecycle = existing.lifecycle().edit(revision, clock.instant());
        var edited = new Proposal(id, lifecycle, resolve(pantry.pantryId(), drafts), null);
        proposals.replaceDraft(pantry.pantryId(), edited);
        return edited;
    }

    public Proposal cancel(OwnedPantry pantry, UUID id, long revision) {
        var existing = load(pantry, id);
        var cancelled = existing.lifecycle().cancel(revision, clock.instant());
        proposals.updateLifecycle(pantry.pantryId(), id, cancelled, null);
        return new Proposal(id, cancelled, List.of(), null);
    }

    public Choices choices(OwnedPantry pantry, Item item) {
        List<Ingredient> names = List.of();
        if (item.ingredientId() == null && item.ingredientName() != null) {
            try { names = ingredients.resolve(pantry.pantryId(), item.ingredientName()).candidates(); }
            catch (IllegalArgumentException invalidName) { /* Keep the existing review issue. */ }
        }
        var entries = item.issues().contains("TARGET_REQUIRED") && item.ingredientId() != null
                ? stock.list(pantry.pantryId(), item.ingredientId(), null, false, null, 100) : List.<com.givemeameal.pantry.domain.StockEntry>of();
        return new Choices(names, entries);
    }

    public record Choices(List<Ingredient> ingredients, List<com.givemeameal.pantry.domain.StockEntry> stock) {}

    private Proposal load(OwnedPantry pantry, UUID id) {
        return proposals.find(pantry.pantryId(), id).orElseThrow(PantryNotFound::new);
    }

    private List<Item> resolve(UUID pantryId, List<DraftItem> drafts) {
        if (drafts.isEmpty() || drafts.size() > 50) {
            throw new ProposalLifecycle.Rejected("INVALID_PROPOSAL_ITEMS");
        }
        var ids = new java.util.HashSet<UUID>();
        var items = new ArrayList<Item>();
        for (DraftItem draft : drafts) {
            UUID id = draft.id() == null ? UUID.randomUUID() : draft.id();
            if (!ids.add(id)) {
                throw new ProposalLifecycle.Rejected("INVALID_PROPOSAL_ITEMS");
            }
            items.add(resolveItem(pantryId, id, draft));
        }
        return items;
    }

    private Item resolveItem(UUID pantryId, UUID id, DraftItem draft) {
        var issues = new ArrayList<String>();
        var operation = parseEnum(Operation.class, draft.operation(), issues, "OPERATION_REQUIRED", "INVALID_OPERATION");
        var unit = parseEnum(Unit.class, draft.unit(), issues, "UNIT_REQUIRED", "UNSUPPORTED_UNIT");
        var location = draft.location() == null ? null
                : parseEnum(Location.class, draft.location(), issues, "INVALID_LOCATION", "INVALID_LOCATION");
        LocalDate expiry = null;
        if (draft.expiryDate() != null) {
            try {
                expiry = LocalDate.parse(draft.expiryDate());
                if (expiry.getYear() < 1 || expiry.getYear() > 9999) {
                    expiry = null;
                    issues.add("INVALID_EXPIRY_DATE");
                }
            } catch (DateTimeParseException e) {
                issues.add("INVALID_EXPIRY_DATE");
            }
        }
        Quantity quantity = null;
        try {
            quantity = Quantity.positive(draft.quantity());
        } catch (Quantity.InvalidQuantity e) {
            issues.add(e.getMessage());
        }
        Ingredient ingredient = resolveIngredient(pantryId, draft, issues);
        com.givemeameal.pantry.domain.StockEntry target = null;
        Selection selection = null;
        if (ingredient != null && (operation == Operation.CONSUME || operation == Operation.DISCARD)) {
            if (draft.stockId() == null) {
                var candidates = stock.list(pantryId, ingredient.id(), null, false, null, 2);
                if (candidates.size() == 1) {
                    target = candidates.getFirst();
                    selection = Selection.AUTOMATIC;
                }
            } else {
                target = stock.findActiveById(pantryId, draft.stockId())
                        .filter(entry -> entry.key().ingredientId().equals(ingredient.id())).orElse(null);
                if (target != null) {
                    selection = Selection.EXPLICIT;
                }
            }
            if (target == null) {
                issues.add("TARGET_REQUIRED");
            } else if (unit != null && target.key().unit() != unit) {
                issues.add("UNIT_MISMATCH");
            }
        }
        return new Item(id, operation, ingredient == null ? null : ingredient.id(),
                ingredient == null ? draft.ingredientName() : ingredient.name(), quantity == null ? null : quantity.value(),
                unit, location, expiry, target == null ? null : target.id(), target == null ? null : target.key(),
                selection, issues);
    }

    private Ingredient resolveIngredient(UUID pantryId, DraftItem draft, List<String> issues) {
        if (draft.ingredientId() != null) {
            var ingredient = ingredients.findVisible(pantryId, draft.ingredientId()).orElse(null);
            if (ingredient == null) {
                issues.add("INGREDIENT_UNKNOWN");
            }
            return ingredient;
        }
        String name = draft.ingredientName();
        if (name == null || name.isBlank()) {
            issues.add("INGREDIENT_REQUIRED");
            return null;
        }
        try {
            var resolution = ingredients.resolve(pantryId, name);
            if (resolution.status() == IngredientCatalog.Status.MATCHED) {
                return resolution.candidates().getFirst();
            }
            issues.add("INGREDIENT_" + resolution.status());
        } catch (IllegalArgumentException e) {
            issues.add("INGREDIENT_REQUIRED");
        }
        return null;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, List<String> issues,
                                                    String missing, String invalid) {
        if (value == null || value.isBlank()) {
            issues.add(missing);
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            issues.add(invalid);
            return null;
        }
    }

    public record DraftItem(UUID id, String operation, UUID ingredientId, String ingredientName, String quantity,
                            String unit, String location, String expiryDate, UUID stockId) {
        public static DraftItem from(InterpretationPort.Candidate candidate) {
            return new DraftItem(null, candidate.operation(), null, candidate.ingredientName(), candidate.quantity(),
                    candidate.unit(), candidate.location(), candidate.expiryDate(), null);
        }
    }
}
