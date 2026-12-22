package com.givemeameal.pantry.adapter.persistence;

import com.givemeameal.pantry.application.StockHistoryQuery;
import com.givemeameal.pantry.application.StockHistoryQuery.Cursor;
import com.givemeameal.pantry.application.StockHistoryQuery.Event;
import com.givemeameal.pantry.application.StockHistoryQuery.Merge;
import com.givemeameal.pantry.application.StockHistoryQuery.Rows;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class StockHistoryRepository implements StockHistoryQuery.Store {
    private final JdbcClient jdbc;

    StockHistoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Rows fetch(UUID pantryId, UUID stockId, Cursor cursor, int limit) {
        return jdbc.sql("""
                WITH RECURSIVE chain(id, merged_into_id) AS (
                    SELECT id, merged_into_id FROM pantry_stock
                    WHERE pantry_id = :pantryId AND id = :stockId
                    UNION ALL
                    SELECT s.id, s.merged_into_id FROM pantry_stock s JOIN chain c ON s.id = c.merged_into_id
                    WHERE s.pantry_id = :pantryId
                ), root AS (
                    SELECT id FROM chain WHERE merged_into_id IS NULL
                ), descendants(id) AS (
                    SELECT id FROM root
                    UNION ALL
                    SELECT s.id FROM pantry_stock s JOIN descendants d ON s.merged_into_id = d.id
                    WHERE s.pantry_id = :pantryId
                ), bounds AS (
                    SELECT (SELECT id FROM root) AS root_id,
                        CASE WHEN CAST(:stockId AS uuid) IS NULL THEN 0 ELSE COALESCE((
                            SELECT max(e.sequence) FROM pantry_inventory_event e
                            JOIN descendants d ON d.id = e.original_stock_id
                            WHERE e.pantry_id = :pantryId AND e.action = 'MERGE'
                        ), 0) END AS lineage_version,
                        COALESCE(CAST(:watermark AS bigint), (
                            SELECT max(e.sequence) FROM pantry_inventory_event e WHERE e.pantry_id = :pantryId
                        ), 0) AS watermark
                )
                SELECT b.root_id, b.lineage_version, b.watermark, page.*
                FROM bounds b
                LEFT JOIN LATERAL (
                    SELECT e.* FROM pantry_inventory_event e
                    WHERE e.pantry_id = :pantryId AND e.sequence <= b.watermark
                        AND (CAST(:before AS bigint) IS NULL OR e.sequence < :before)
                        AND (CAST(:stockId AS uuid) IS NULL OR e.original_stock_id IN (SELECT id FROM descendants))
                    ORDER BY e.sequence DESC LIMIT :limit
                ) page ON true
                ORDER BY page.sequence DESC
                """)
                .param("pantryId", pantryId).param("stockId", stockId)
                .param("watermark", cursor == null ? null : cursor.watermark())
                .param("before", cursor == null ? null : cursor.before()).param("limit", limit)
                .query(rs -> {
                    if (!rs.next()) {
                        throw new IllegalStateException("History bounds row missing");
                    }
                    UUID root = rs.getObject("root_id", UUID.class);
                    long lineageVersion = rs.getLong("lineage_version");
                    long watermark = rs.getLong("watermark");
                    var events = new ArrayList<Event>();
                    do {
                        UUID id = rs.getObject("id", UUID.class);
                        if (id != null) {
                            UUID source = rs.getObject("merge_source_id", UUID.class);
                            Merge merge = source == null ? null : new Merge(source,
                                    rs.getObject("merge_target_id", UUID.class), rs.getObject("merge_result_id", UUID.class));
                            events.add(new Event(rs.getLong("sequence"), id, rs.getObject("original_stock_id", UUID.class),
                                    rs.getObject("operation_group_id", UUID.class), rs.getString("action"),
                                    rs.getObject("actor_id", UUID.class), rs.getString("source"),
                                    rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                                    rs.getString("before_snapshot"), rs.getString("after_snapshot"),
                                    rs.getString("quantity_delta"), rs.getString("delta_unit"), merge,
                                    rs.getObject("recipe_id", UUID.class), rs.getString("recipe_title")));
                        }
                    } while (rs.next());
                    return new Rows(root, lineageVersion, watermark, events);
                });
    }
}
