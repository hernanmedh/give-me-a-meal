package com.givemeameal.recipes.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public final class RecipeAvailability {
    private RecipeAvailability() {}

    public static List<Item> compare(List<Recipe.Requirement> requirements, List<StockAmount> stock) {
        Map<UUID, List<StockAmount>> byIngredient = stock.stream().collect(Collectors.groupingBy(StockAmount::ingredientId));
        return requirements.stream().map(requirement ->
                compare(requirement, byIngredient.getOrDefault(requirement.ingredientId(), List.of()))).toList();
    }

    private static Item compare(Recipe.Requirement requirement, List<StockAmount> stock) {
        var available = stock.stream().filter(amount -> requirement.unit().equals(amount.unit()))
                .map(StockAmount::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        var shortage = requirement.quantity().subtract(available).max(BigDecimal.ZERO).setScale(3);
        Status status;
        if (shortage.signum() == 0) {
            status = Status.AVAILABLE;
        } else if (available.signum() > 0) {
            status = Status.PARTLY_AVAILABLE;
        } else {
            status = Status.MISSING;
        }
        boolean otherUnitStockPresent = status == Status.MISSING && stock.stream().anyMatch(amount ->
                amount.quantity().signum() > 0 && !amount.unit().equals(requirement.unit()));
        return new Item(requirement.ingredientId(), status, requirement.quantity(), shortage, requirement.unit(), otherUnitStockPresent);
    }

    public enum Status { AVAILABLE, PARTLY_AVAILABLE, MISSING }

    public record StockAmount(UUID ingredientId, String unit, BigDecimal quantity) {}
    public record Item(UUID ingredientId, Status status, BigDecimal requiredQuantity, BigDecimal shortageQuantity,
                       String unit, boolean otherUnitStockPresent) {}
}
