package com.givemeameal.pantry.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.givemeameal.pantry.application.StockHistoryQuery.Cursor;
import com.givemeameal.pantry.application.StockHistoryQuery.Event;
import com.givemeameal.pantry.application.StockHistoryQuery.Rows;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockHistoryQueryTest {
    private final UUID pantry = UUID.randomUUID();
    private final UUID requested = UUID.randomUUID();
    private final UUID root = UUID.randomUUID();

    @Test
    void carriesTheWatermarkAndTheLastVisibleSequenceAcrossPages() {
        var first = new StockHistoryQuery((owner, entry, cursor, limit) -> {
            assertThat(limit).isEqualTo(2);
            return new Rows(root, 9, 12, List.of(event(12), event(10)));
        }).list(pantry, requested, null, 1);

        assertThat(first.rootId()).isEqualTo(root);
        assertThat(first.items()).extracting(Event::sequence).containsExactly(12L);
        assertThat(first.next()).isEqualTo(new Cursor(root, 9, 12, 12));
    }

    @Test
    void rejectsTheOldCursorAfterLineageChanges() {
        var cursor = new Cursor(root, 9, 12, 10);
        var query = new StockHistoryQuery((owner, entry, page, limit) -> new Rows(root, 13, 12, List.of()));

        assertThatThrownBy(() -> query.list(pantry, requested, cursor, 5))
                .isInstanceOf(StockHistoryQuery.HistoryChanged.class);
    }

    private Event event(long sequence) {
        return new Event(sequence, UUID.randomUUID(), requested, UUID.randomUUID(), "ADD", pantry,
                "MANUAL", Instant.EPOCH, null, "{}", "1.000", "g", null, null, null);
    }
}
