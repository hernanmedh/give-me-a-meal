package com.givemeameal.pantry.domain;

import java.time.LocalDate;
import java.util.UUID;

public record StockEntry(UUID id, Key key, String ingredientName, Quantity quantity, long revision) {
    public StockEntry add(Quantity amount) {
        return new StockEntry(id, key, ingredientName, quantity.plus(amount), revision + 1);
    }

    public record Key(UUID ingredientId, Unit unit, Location location, LocalDate expiryDate) {}

    public enum Unit { count, g, kg, mL, L }
    public enum Location { PANTRY, REFRIGERATOR, FREEZER }
}
