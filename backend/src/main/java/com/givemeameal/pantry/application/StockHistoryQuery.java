package com.givemeameal.pantry.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class StockHistoryQuery {
    private final Store store;

    public StockHistoryQuery(Store store) {
        this.store = store;
    }

    public Page list(UUID pantryId, UUID stockId, Cursor cursor, int limit) {
        var result = store.fetch(pantryId, stockId, cursor, limit + 1);
        if (stockId != null && result.rootId() == null) {
            throw new PantryCommandExecutor.PantryNotFound();
        }
        if (cursor != null && (!java.util.Objects.equals(cursor.rootId(), result.rootId())
                || cursor.lineageVersion() != result.lineageVersion())) {
            throw new HistoryChanged();
        }
        boolean more = result.events().size() > limit;
        var items = List.copyOf(more ? result.events().subList(0, limit) : result.events());
        Cursor next = more ? new Cursor(result.rootId(), result.lineageVersion(), result.watermark(),
                items.getLast().sequence()) : null;
        return new Page(result.rootId(), items, next);
    }

    public interface Store {
        Rows fetch(UUID pantryId, UUID stockId, Cursor cursor, int limit);
    }

    public record Rows(UUID rootId, long lineageVersion, long watermark, List<Event> events) {}
    public record Cursor(UUID rootId, long lineageVersion, long watermark, long before) {}
    public record Page(UUID rootId, List<Event> items, Cursor next) {}
    public record Event(long sequence, UUID eventId, UUID originalStockId, UUID operationGroupId,
                        String action, UUID actorId, String source, Instant occurredAt,
                        String before, String after, String quantityDelta, String deltaUnit, Merge merge,
                        UUID recipeId, String recipeTitle) {}
    public record Merge(UUID sourceId, UUID targetId, UUID resultId) {}
    public static final class HistoryChanged extends RuntimeException {}
}
