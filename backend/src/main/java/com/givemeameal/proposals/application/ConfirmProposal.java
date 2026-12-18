package com.givemeameal.proposals.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.application.PantryCommandExecutor.PantryNotFound;
import com.givemeameal.pantry.application.StockStore;
import com.givemeameal.pantry.application.StockMutations;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockAdjustment;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.proposals.application.ProposalStore.Item;
import com.givemeameal.proposals.application.ProposalStore.Operation;
import com.givemeameal.proposals.application.ProposalStore.Selection;
import com.givemeameal.proposals.domain.ProposalLifecycle;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

public class ConfirmProposal {
    private final ProposalStore proposals;
    private final StockStore stock;
    private final Clock clock;

    public ConfirmProposal(ProposalStore proposals, StockStore stock, Clock clock) {
        this.proposals = proposals;
        this.stock = stock;
        this.clock = clock;
    }

    // Run inside the owner-scoped command transaction so all changes and the receipt commit together.
    public String execute(OwnedPantry pantry, UUID proposalId, long revision, Function<Confirmation, String> encode) {
        UUID pantryId = pantry.pantryId();
        var proposal = proposals.find(pantryId, proposalId).orElseThrow(PantryNotFound::new);
        Instant now = clock.instant();
        var lifecycle = proposal.lifecycle().confirm(revision, now);
        if (proposal.lifecycle().state() == ProposalLifecycle.State.CONFIRMED) {
            return proposal.confirmedResult();
        }
        var changes = new ArrayList<Applied>();
        for (Item item : proposal.items()) {
            if (!item.issues().isEmpty()) {
                throw new ItemRejected(item.id(), "UNRESOLVED_PROPOSAL");
            }
            try {
                changes.add(apply(pantry, proposalId, item, now));
            } catch (Quantity.InvalidQuantity | StockAdjustment.Rejected rejected) {
                throw new ItemRejected(item.id(), rejected.getMessage());
            }
        }
        String result = encode.apply(new Confirmation(proposalId, revision, List.copyOf(changes)));
        proposals.updateLifecycle(pantryId, proposalId, lifecycle, result);
        return result;
    }

    private Applied apply(OwnedPantry pantry, UUID proposalId, Item item, Instant now) {
        UUID pantryId = pantry.pantryId();
        var amount = new Quantity(item.quantity()).requirePositive();
        StockEntry before;
        StockEntry after;
        var delta = amount.value();
        if (item.operation() == Operation.ADD) {
            var key = new StockEntry.Key(item.ingredientId(), item.unit(), item.location(), item.expiryDate());
            var change = new StockMutations(stock).add(pantryId, key, item.ingredientName(), amount);
            before = change.before();
            after = change.after();
        } else {
            before = stock.findActiveById(pantryId, item.stockId())
                    .orElseThrow(() -> new ItemRejected(item.id(), "TARGET_CHANGED"));
            if (item.selection() == Selection.AUTOMATIC) {
                var candidates = stock.list(pantryId, item.ingredientId(), null, false, null, 2);
                if (candidates.size() != 1 || !candidates.getFirst().id().equals(before.id())) {
                    throw new ItemRejected(item.id(), "TARGET_REQUIRED");
                }
            }
            var change = new StockMutations(stock).deduct(pantryId, before, item.reviewedKey(), item.unit(), amount);
            after = change.after();
            delta = change.delta();
        }
        UUID eventId = stock.appendProposalChange(pantryId, pantry.ownerId(), item.operation().name(),
                proposalId, item.id(), new StockAdjustment.Change(before, after, delta), now);
        return new Applied(item.id(), after.id(), after.quantity().decimal(), after.key().unit().name(), eventId);
    }

    public record Confirmation(UUID proposalId, long revision, List<Applied> changes) {}
    public record Applied(UUID itemId, UUID stockId, String quantity, String unit, UUID eventId) {}

    public static final class ItemRejected extends RuntimeException {
        private final UUID itemId;

        public ItemRejected(UUID itemId, String code) {
            super(code);
            this.itemId = itemId;
        }

        public UUID itemId() {
            return itemId;
        }
    }
}
