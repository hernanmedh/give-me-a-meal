package com.givemeameal.proposals.application;

import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import com.givemeameal.proposals.domain.ProposalLifecycle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProposalStore {
    Optional<Proposal> find(UUID pantryId, UUID id);
    void insert(UUID pantryId, Proposal proposal);
    void replaceDraft(UUID pantryId, Proposal proposal);
    void updateLifecycle(UUID pantryId, UUID id, ProposalLifecycle lifecycle, String confirmedResult);
    void removeDraftItems(UUID pantryId, UUID id);

    record Proposal(UUID id, ProposalLifecycle lifecycle, List<Item> items, String confirmedResult) {
        public Proposal {
            items = List.copyOf(items);
        }
    }

    enum Operation { ADD, CONSUME, DISCARD }
    enum Selection { AUTOMATIC, EXPLICIT }

    record Item(UUID id, Operation operation, UUID ingredientId, String ingredientName,
                BigDecimal quantity, Unit unit, Location location, LocalDate expiryDate,
                UUID stockId, Key reviewedKey, Selection selection, List<String> issues) {
        public Item {
            issues = List.copyOf(issues);
        }
    }
}
