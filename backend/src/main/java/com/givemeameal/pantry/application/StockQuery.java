package com.givemeameal.pantry.application;

import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockEntry.Location;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class StockQuery {
    private final StockStore store;
    private final Clock clock;

    public StockQuery(StockStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public Page list(UUID pantryId, UUID ingredientId, Location location, boolean filterLocation,
                     UUID afterId, int limit) {
        var rows = store.list(pantryId, ingredientId, location, filterLocation, afterId, limit + 1);
        boolean hasMore = rows.size() > limit;
        List<StockEntry> entries = List.copyOf(hasMore ? rows.subList(0, limit) : rows);
        return new Page(entries, hasMore ? entries.getLast().id() : null,
                currentDate(pantryId));
    }

    public LocalDate currentDate(UUID pantryId) {
        return LocalDate.now(clock.withZone(store.pantryZone(pantryId)));
    }

    public record Page(List<StockEntry> items, UUID nextId, LocalDate pantryDate) {}
}
