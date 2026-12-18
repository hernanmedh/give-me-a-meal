package com.givemeameal.pantry.domain;

import com.givemeameal.pantry.domain.StockAdjustment.Rejected;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockAdjustmentTest {
    private final Key originalKey = new Key(UUID.randomUUID(), Unit.g, Location.FREEZER, LocalDate.of(2026, 12, 1));
    private final StockEntry original = new StockEntry(UUID.randomUUID(), originalKey, "Chicken",
            Quantity.positive("500"), 3);

    @Test
    void deductsAgainstTheCurrentBalanceAndReturnsASignedDelta() {
        var change = StockAdjustment.deduct(original, originalKey, Unit.g, Quantity.positive("0.001"));

        assertThat(change.after().id()).isEqualTo(original.id());
        assertThat(change.after().quantity().decimal()).isEqualTo("499.999");
        assertThat(change.after().revision()).isEqualTo(4);
        assertThat(change.delta()).isEqualByComparingTo("-0.001");
    }

    @Test
    void rejectsAReclassifiedTargetAndInsufficientStock() {
        var reviewed = new Key(originalKey.ingredientId(), Unit.g, Location.REFRIGERATOR, originalKey.expiryDate());
        assertThatThrownBy(() -> StockAdjustment.deduct(original, reviewed, Unit.g, Quantity.positive("1")))
                .isInstanceOf(Rejected.class).hasMessage("TARGET_CHANGED");
        assertThatThrownBy(() -> StockAdjustment.deduct(original, originalKey, Unit.g, Quantity.positive("500.001")))
                .isInstanceOf(Rejected.class).hasMessage("INSUFFICIENT_STOCK");
    }

    @Test
    void setsZeroAndRejectsStaleRevisionOrUnitConversion() {
        var zero = new Quantity(BigDecimal.ZERO);
        assertThat(StockAdjustment.set(original, 3, Unit.g, zero).delta()).isEqualByComparingTo("-500");
        assertThatThrownBy(() -> StockAdjustment.set(original, 2, Unit.g, zero))
                .isInstanceOf(Rejected.class).hasMessage("STALE_REVISION");
        assertThatThrownBy(() -> StockAdjustment.set(original, 3, Unit.kg, zero))
                .isInstanceOf(Rejected.class).hasMessage("UNIT_MISMATCH");
    }

    @Test
    void requiresAnExplicitReplacementForUnitCorrectionAndPreservesBothSnapshots() {
        var correctedKey = new Key(originalKey.ingredientId(), Unit.kg, originalKey.location(), originalKey.expiryDate());
        assertThatThrownBy(() -> StockAdjustment.correct(original, 3, correctedKey, "Chicken", null, null))
                .isInstanceOf(Rejected.class).hasMessage("QUANTITY_REQUIRED");

        var result = StockAdjustment.correct(original, 3, correctedKey, "Chicken", Quantity.positive("0.5"), null);
        assertThat(result.correction().before()).isEqualTo(original);
        assertThat(result.correction().after().key()).isEqualTo(correctedKey);
        assertThat(result.correction().after().quantity().decimal()).isEqualTo("0.500");
        assertThat(result.correction().delta()).isNull();
        assertThat(result.mergeTarget()).isNull();
    }

    @Test
    void mergesTheCorrectedQuantityAndKeepsBothOriginalIds() {
        var targetKey = new Key(UUID.randomUUID(), Unit.g, originalKey.location(), originalKey.expiryDate());
        var target = new StockEntry(UUID.randomUUID(), targetKey, "Turkey", Quantity.positive("100"), 2);
        var result = StockAdjustment.correct(original, 3, targetKey, "Turkey", Quantity.positive("250"), target);

        assertThat(result.correction().after().id()).isEqualTo(original.id());
        assertThat(result.mergeTarget().before()).isEqualTo(target);
        assertThat(result.mergeTarget().after().id()).isEqualTo(target.id());
        assertThat(result.mergeTarget().after().quantity().decimal()).isEqualTo("350.000");
        assertThat(result.mergeTarget().delta()).isEqualByComparingTo("250");
    }
}
