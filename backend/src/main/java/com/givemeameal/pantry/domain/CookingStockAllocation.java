package com.givemeameal.pantry.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record CookingStockAllocation(List<Portion> portions, List<Total> totals) {
    public static CookingStockAllocation plan(List<Requirement> requirements, List<StockEntry> entries, LocalDate today) {
        var portions = new ArrayList<Portion>();
        var totals = new ArrayList<Total>();
        var eligible = entries.stream().filter(entry -> entry.quantity().value().signum() > 0)
                .filter(entry -> entry.key().expiryDate() == null || !entry.key().expiryDate().isBefore(today))
                .sorted(Comparator.comparing((StockEntry entry) -> entry.key().expiryDate(),
                        Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(entry -> entry.id().toString()))
                .toList();
        for (var requirement : requirements) {
            var remaining = requirement.quantity().value();
            for (var entry : eligible) {
                if (remaining.signum() == 0) break;
                if (!entry.key().ingredientId().equals(requirement.ingredientId())
                        || entry.key().unit() != requirement.unit()) continue;
                var amount = remaining.min(entry.quantity().value());
                portions.add(new Portion(entry, new Quantity(amount)));
                remaining = remaining.subtract(amount);
            }
            totals.add(new Total(requirement.ingredientId(), requirement.unit().name(),
                    requirement.quantity().value().subtract(remaining).toPlainString(), remaining.toPlainString()));
        }
        return new CookingStockAllocation(List.copyOf(portions), List.copyOf(totals));
    }

    public boolean hasShortage() {
        return totals.stream().anyMatch(total -> !total.missing().equals("0.000"));
    }

    public record Requirement(UUID ingredientId, StockEntry.Unit unit, Quantity quantity) {}
    public record Portion(StockEntry entry, Quantity quantity) {}
    public record Total(UUID ingredientId, String unit, String deduct, String missing) {}
}
