package com.givemeameal.pantry.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PantryAvailabilitySnapshot {
    List<Amount> amounts(UUID pantryId, List<UUID> ingredientIds);

    record Amount(UUID ingredientId, String unit, BigDecimal quantity) {}
}
