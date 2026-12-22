package com.givemeameal.pantry.application;

import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockAdjustment.Change;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockStore {
    Optional<StockEntry> findMatch(UUID pantryId, Key key);
    void insert(UUID pantryId, StockEntry entry);
    void updateBalance(UUID pantryId, StockEntry entry);
    UUID appendAddition(UUID pantryId, UUID actorId, StockEntry before, StockEntry after,
                        Quantity amount, Instant occurredAt);
    List<StockEntry> list(UUID pantryId, UUID ingredientId, Location location, boolean filterLocation,
                          UUID afterId, int limit);
    Optional<StockEntry> findActiveById(UUID pantryId, UUID id);
    Optional<UUID> findSurvivingId(UUID pantryId, UUID retiredId);
    void updateKeyAndBalance(UUID pantryId, StockEntry entry);
    void retire(UUID pantryId, UUID sourceId, UUID targetId);
    UUID appendAdjustment(UUID pantryId, UUID actorId, AdjustmentEvent event);

    record AdjustmentEvent(String action, UUID groupId, UUID originalStockId, Change change,
                           UUID mergeTargetId, Instant occurredAt) {}

    UUID appendProposalChange(UUID pantryId, UUID actorId, String action, UUID proposalId,
                              UUID itemId, Change change, Instant occurredAt);

    ZoneId pantryZone(UUID pantryId);
    List<StockEntry> cookingEntries(UUID pantryId, List<UUID> ingredientIds, LocalDate today);
    UUID appendCookingChange(UUID pantryId, UUID actorId, UUID actionId, UUID recipeId, String recipeTitle,
                             Change change, Instant occurredAt);
}
