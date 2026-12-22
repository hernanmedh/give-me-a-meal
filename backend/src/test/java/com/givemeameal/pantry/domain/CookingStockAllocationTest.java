package com.givemeameal.pantry.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CookingStockAllocationTest {
    @Test
    void excludesExpiredDepletedAndIncompatibleStockAndOrdersByDateThenId() {
        var today = LocalDate.of(2026, 12, 21);
        var chicken = UUID.randomUUID();
        var first = entry(1, chicken, "g", today, "100.001");
        var second = entry(2, chicken, "g", today, "100");
        var undated = entry(3, chicken, "g", null, "100");
        var requirement = new CookingStockAllocation.Requirement(chicken, StockEntry.Unit.g, Quantity.positive("500"));
        var result = CookingStockAllocation.plan(List.of(requirement), List.of(undated, second, first,
                entry(4, chicken, "g", today.minusDays(1), "500"),
                entry(5, chicken, "kg", today, "2"), entry(6, chicken, "g", today, "0")), today);
        assertThat(result.portions()).extracting(CookingStockAllocation.Portion::entry).containsExactly(first, second, undated);
        assertThat(result.totals()).containsExactly(new CookingStockAllocation.Total(chicken, "g", "300.001", "199.999"));
        assertThat(result.hasShortage()).isTrue();
    }

    private StockEntry entry(long id, UUID ingredient, String unit, LocalDate expiry, String quantity) {
        return new StockEntry(new UUID(0, id), new StockEntry.Key(ingredient, StockEntry.Unit.valueOf(unit),
                null, expiry), "Chicken", Quantity.parse(quantity), 1);
    }
}
