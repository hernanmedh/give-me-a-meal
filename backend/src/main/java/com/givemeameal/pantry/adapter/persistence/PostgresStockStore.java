package com.givemeameal.pantry.adapter.persistence;

import com.givemeameal.pantry.application.StockStore;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
class PostgresStockStore implements StockStore {
    private static final String SELECT = """
            SELECT s.id, s.ingredient_id, i.display_name, s.unit, s.location, s.expiry_date,
                   s.quantity, s.revision
            FROM pantry_stock s JOIN ingredient i ON i.id = s.ingredient_id
            WHERE s.pantry_id = :pantryId AND s.merged_into_id IS NULL
            """;
    private final JdbcClient jdbc;
    private final ObjectMapper json;

    PostgresStockStore(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Optional<StockEntry> findMatch(UUID pantryId, Key key) {
        return jdbc.sql(SELECT + """
                AND s.ingredient_id = :ingredientId AND s.unit = :unit
                AND s.location IS NOT DISTINCT FROM CAST(:location AS text)
                AND s.expiry_date IS NOT DISTINCT FROM CAST(:expiryDate AS date)
                """)
                .param("pantryId", pantryId).param("ingredientId", key.ingredientId())
                .param("unit", key.unit().name()).param("location", locationName(key.location()))
                .param("expiryDate", key.expiryDate()).query(PostgresStockStore::row).optional();
    }

    @Override
    public void insert(UUID pantryId, StockEntry entry) {
        jdbc.sql("""
                INSERT INTO pantry_stock (pantry_id, id, ingredient_id, unit, location, expiry_date, quantity, revision)
                VALUES (:pantryId, :id, :ingredientId, :unit, :location, :expiryDate, :quantity, :revision)
                """)
                .param("pantryId", pantryId).param("id", entry.id()).param("ingredientId", entry.key().ingredientId())
                .param("unit", entry.key().unit().name()).param("location", locationName(entry.key().location()))
                .param("expiryDate", entry.key().expiryDate()).param("quantity", entry.quantity().value())
                .param("revision", entry.revision()).update();
    }

    @Override
    public void updateBalance(UUID pantryId, StockEntry entry) {
        int changed = jdbc.sql("""
                UPDATE pantry_stock SET quantity = :quantity, revision = :revision
                WHERE pantry_id = :pantryId AND id = :id AND merged_into_id IS NULL
                """)
                .param("pantryId", pantryId).param("id", entry.id()).param("quantity", entry.quantity().value())
                .param("revision", entry.revision()).update();
        if (changed != 1) {
            throw new IllegalStateException("Expected one stock entry to update");
        }
    }

    @Override
    public UUID appendAddition(UUID pantryId, UUID actorId, StockEntry before, StockEntry after,
                               Quantity amount, Instant occurredAt) {
        UUID eventId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO pantry_inventory_event (
                    pantry_id, id, original_stock_id, operation_group_id, action, actor_id, source,
                    occurred_at, before_snapshot, after_snapshot, quantity_delta, delta_unit
                ) VALUES (
                    :pantryId, :eventId, :stockId, :eventId, 'ADD', :actorId, 'MANUAL',
                    :occurredAt, CAST(:before AS jsonb), CAST(:after AS jsonb), :delta, :unit
                )
                """)
                .param("pantryId", pantryId).param("eventId", eventId).param("stockId", after.id())
                .param("actorId", actorId).param("occurredAt", OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC))
                .param("before", before == null ? null : snapshot(before)).param("after", snapshot(after))
                .param("delta", amount.value()).param("unit", after.key().unit().name()).update();
        return eventId;
    }

    @Override
    public List<StockEntry> list(UUID pantryId, UUID ingredientId, Location location,
                                 boolean filterLocation, UUID afterId, int limit) {
        return jdbc.sql(SELECT + """
                AND s.quantity > 0
                AND (CAST(:ingredientId AS uuid) IS NULL OR s.ingredient_id = :ingredientId)
                AND (NOT :filterLocation OR s.location IS NOT DISTINCT FROM CAST(:location AS text))
                AND (CAST(:afterId AS uuid) IS NULL OR s.id > :afterId)
                ORDER BY s.id LIMIT :limit
                """)
                .param("pantryId", pantryId).param("ingredientId", ingredientId).param("filterLocation", filterLocation)
                .param("location", locationName(location)).param("afterId", afterId).param("limit", limit)
                .query(PostgresStockStore::row).list();
    }

    @Override
    public ZoneId pantryZone(UUID pantryId) {
        return ZoneId.of(jdbc.sql("SELECT time_zone FROM pantry WHERE id = :pantryId")
                .param("pantryId", pantryId).query(String.class).single());
    }

    @Override
    public Optional<StockEntry> findActiveById(UUID pantryId, UUID id) {
        return jdbc.sql(SELECT + " AND s.id = :id")
                .param("pantryId", pantryId).param("id", id).query(PostgresStockStore::row).optional();
    }

    @Override
    public Optional<UUID> findSurvivingId(UUID pantryId, UUID retiredId) {
        return jdbc.sql("""
                WITH RECURSIVE lineage(id, merged_into_id) AS (
                    SELECT id, merged_into_id FROM pantry_stock
                    WHERE pantry_id = :pantryId AND id = :retiredId AND merged_into_id IS NOT NULL
                    UNION ALL
                    SELECT s.id, s.merged_into_id FROM pantry_stock s
                    JOIN lineage l ON l.merged_into_id = s.id
                    WHERE s.pantry_id = :pantryId
                )
                SELECT id FROM lineage WHERE merged_into_id IS NULL
                """)
                .param("pantryId", pantryId).param("retiredId", retiredId).query(UUID.class).optional();
    }

    @Override
    public void updateKeyAndBalance(UUID pantryId, StockEntry entry) {
        var key = entry.key();
        int changed = jdbc.sql("""
                UPDATE pantry_stock SET ingredient_id = :ingredientId, unit = :unit,
                    location = :location, expiry_date = :expiryDate, quantity = :quantity, revision = :revision
                WHERE pantry_id = :pantryId AND id = :id AND merged_into_id IS NULL
                """)
                .param("pantryId", pantryId).param("id", entry.id())
                .param("ingredientId", key.ingredientId()).param("unit", key.unit().name())
                .param("location", locationName(key.location())).param("expiryDate", key.expiryDate())
                .param("quantity", entry.quantity().value()).param("revision", entry.revision()).update();
        if (changed != 1) {
            throw new IllegalStateException("Expected one stock entry to correct");
        }
    }

    @Override
    public void retire(UUID pantryId, UUID sourceId, UUID targetId) {
        int changed = jdbc.sql("""
                UPDATE pantry_stock SET merged_into_id = :targetId, quantity = 0, revision = revision + 1
                WHERE pantry_id = :pantryId AND id = :sourceId AND merged_into_id IS NULL
                """)
                .param("pantryId", pantryId).param("sourceId", sourceId).param("targetId", targetId).update();
        if (changed != 1) {
            throw new IllegalStateException("Expected one stock entry to retire");
        }
    }

    @Override
    public UUID appendAdjustment(UUID pantryId, UUID actorId, AdjustmentEvent event) {
        UUID eventId = UUID.randomUUID();
        var change = event.change();
        UUID source = event.mergeTargetId() == null ? null : event.originalStockId();
        jdbc.sql("""
                INSERT INTO pantry_inventory_event (
                    pantry_id, id, original_stock_id, operation_group_id, action, actor_id, source,
                    occurred_at, before_snapshot, after_snapshot, quantity_delta, delta_unit,
                    merge_source_id, merge_target_id, merge_result_id
                ) VALUES (
                    :pantryId, :eventId, :stockId, :groupId, :action, :actorId, 'MANUAL',
                    :occurredAt, CAST(:before AS jsonb), CAST(:after AS jsonb), :delta, :unit,
                    :mergeSource, :mergeTarget, :mergeTarget
                )
                """)
                .param("pantryId", pantryId).param("eventId", eventId).param("stockId", event.originalStockId())
                .param("groupId", event.groupId()).param("action", event.action()).param("actorId", actorId)
                .param("occurredAt", OffsetDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC))
                .param("before", snapshot(change.before())).param("after", snapshot(change.after()))
                .param("delta", change.delta())
                .param("unit", change.delta() == null ? null : change.after().key().unit().name())
                .param("mergeSource", source).param("mergeTarget", event.mergeTargetId()).update();
        return eventId;
    }

    @Override
    public UUID appendProposalChange(UUID pantryId, UUID actorId, String action, UUID proposalId,
                                     UUID itemId, com.givemeameal.pantry.domain.StockAdjustment.Change change,
                                     Instant occurredAt) {
        UUID eventId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO pantry_inventory_event (
                    pantry_id, id, original_stock_id, operation_group_id, action, actor_id, source,
                    occurred_at, before_snapshot, after_snapshot, quantity_delta, delta_unit, proposal_id, proposal_item_id
                ) VALUES (
                    :pantry, :id, :stock, :proposal, :action, :actor, 'NATURAL_LANGUAGE',
                    :occurredAt, CAST(:before AS jsonb), CAST(:after AS jsonb), :delta, :unit, :proposal, :item
                )
                """)
                .param("pantry", pantryId).param("id", eventId).param("stock", change.after().id())
                .param("proposal", proposalId).param("action", action).param("actor", actorId)
                .param("occurredAt", occurredAt.atOffset(ZoneOffset.UTC))
                .param("before", change.before() == null ? null : snapshot(change.before()))
                .param("after", snapshot(change.after())).param("delta", change.delta())
                .param("unit", change.after().key().unit().name()).param("item", itemId).update();
        return eventId;
    }

    private String snapshot(StockEntry entry) {
        var key = entry.key();
        return json.writeValueAsString(new Snapshot(entry.id(), key.ingredientId(), entry.ingredientName(),
                entry.quantity().decimal(), key.unit(), key.location(), key.expiryDate()));
    }

    @Override
    public List<StockEntry> cookingEntries(UUID pantryId, List<UUID> ingredientIds, LocalDate today) {
        if (ingredientIds.isEmpty()) return List.of();
        return jdbc.sql(SELECT + """
                AND s.quantity > 0 AND s.ingredient_id IN (:ingredients)
                AND (s.expiry_date IS NULL OR s.expiry_date >= :today)
                """).param("pantryId", pantryId).param("ingredients", ingredientIds)
                .param("today", today).query(PostgresStockStore::row).list();
    }

    @Override
    public UUID appendCookingChange(UUID pantryId, UUID actorId, UUID actionId, UUID recipeId, String recipeTitle,
                                    com.givemeameal.pantry.domain.StockAdjustment.Change change, Instant occurredAt) {
        var eventId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO pantry_inventory_event (pantry_id, id, original_stock_id, operation_group_id, action,
                    actor_id, source, occurred_at, before_snapshot, after_snapshot, quantity_delta, delta_unit,
                    recipe_id, recipe_title)
                VALUES (:pantry, :id, :stock, :group, 'CONSUME', :actor, 'RECIPE_COOKING', :time,
                    CAST(:before AS jsonb), CAST(:after AS jsonb), :delta, :unit, :recipe, :title)
                """).param("pantry", pantryId).param("id", eventId).param("stock", change.after().id())
                .param("group", actionId).param("actor", actorId).param("time", occurredAt.atOffset(ZoneOffset.UTC))
                .param("before", snapshot(change.before())).param("after", snapshot(change.after()))
                .param("delta", change.delta()).param("unit", change.after().key().unit().name())
                .param("recipe", recipeId).param("title", recipeTitle).update();
        return eventId;
    }

    private record Snapshot(UUID id, UUID ingredientId, String ingredientName, String quantity,
                            Unit unit, Location location, LocalDate expiryDate) {}

    private static String locationName(Location location) {
        return location == null ? null : location.name();
    }

    private static StockEntry row(ResultSet rs, int index) throws SQLException {
        String location = rs.getString("location");
        var key = new Key(rs.getObject("ingredient_id", UUID.class), Unit.valueOf(rs.getString("unit")),
                location == null ? null : Location.valueOf(location), rs.getObject("expiry_date", LocalDate.class));
        return new StockEntry(rs.getObject("id", UUID.class), key, rs.getString("display_name"),
                new Quantity(rs.getBigDecimal("quantity")), rs.getLong("revision"));
    }
}
