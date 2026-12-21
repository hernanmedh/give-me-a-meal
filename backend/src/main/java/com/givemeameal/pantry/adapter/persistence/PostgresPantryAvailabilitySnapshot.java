package com.givemeameal.pantry.adapter.persistence;

import com.givemeameal.pantry.application.PantryAvailabilitySnapshot;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PostgresPantryAvailabilitySnapshot implements PantryAvailabilitySnapshot {
    private final JdbcClient jdbc;
    private final Clock clock;

    PostgresPantryAvailabilitySnapshot(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public List<Amount> amounts(UUID pantryId, List<UUID> ingredientIds) {
        if (ingredientIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT s.ingredient_id, s.unit, sum(s.quantity) AS quantity
                FROM pantry_stock s JOIN pantry p ON p.id = s.pantry_id
                WHERE s.pantry_id = :pantryId AND s.ingredient_id IN (:ingredients)
                  AND s.merged_into_id IS NULL AND s.quantity > 0
                  AND (s.expiry_date IS NULL OR s.expiry_date >=
                       CAST(timezone(p.time_zone, CAST(:instant AS timestamptz)) AS date))
                GROUP BY s.ingredient_id, s.unit
                """).param("pantryId", pantryId).param("ingredients", ingredientIds)
                .param("instant", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))
                .query(Amount.class).list();
    }
}
