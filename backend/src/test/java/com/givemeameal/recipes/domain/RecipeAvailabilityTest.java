package com.givemeameal.recipes.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeAvailabilityTest {
    @Test
    void comparesDecimalsAcrossEligibleRowsAndDoesNotConvertUnits() {
        var chicken = UUID.randomUUID();
        var recipe = new Recipe.Requirement(chicken, "Chicken", new BigDecimal("500.001"), "g");
        var partial = RecipeAvailability.compare(List.of(recipe), List.of(
                stock(chicken, "g", "100.001"), stock(chicken, "g", "200"),
                stock(UUID.randomUUID(), "g", "10000"), stock(chicken, "kg", "10"))).getFirst();
        assertThat(partial.status()).isEqualTo(RecipeAvailability.Status.PARTLY_AVAILABLE);
        assertThat(partial.shortageQuantity()).isEqualByComparingTo("200.000");
        var differentUnit = RecipeAvailability.compare(List.of(recipe), List.of(stock(chicken, "kg", "1"))).getFirst();
        assertThat(differentUnit.status()).isEqualTo(RecipeAvailability.Status.MISSING);
        assertThat(differentUnit.otherUnitStockPresent()).isTrue();
        var enough = RecipeAvailability.compare(List.of(recipe), List.of(stock(chicken, "g", "1999999999999.998"))).getFirst();
        assertThat(enough.status()).isEqualTo(RecipeAvailability.Status.AVAILABLE);
        assertThat(enough.shortageQuantity()).isEqualByComparingTo("0");
    }

    private static RecipeAvailability.StockAmount stock(UUID id, String unit, String amount) {
        return new RecipeAvailability.StockAmount(id, unit, new BigDecimal(amount));
    }
}
