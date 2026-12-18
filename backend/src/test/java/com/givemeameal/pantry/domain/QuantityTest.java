package com.givemeameal.pantry.domain;

import com.givemeameal.pantry.domain.Quantity.InvalidQuantity;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuantityTest {
    @Test
    void preservesExactDecimalsAndSupportsZeroBalance() {
        assertThat(Quantity.positive("0.0010").plus(Quantity.positive("0.009")).decimal()).isEqualTo("0.010");
        assertThat(new Quantity(BigDecimal.ZERO).decimal()).isEqualTo("0.000");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.001", "0.0001", "1e3", "1,000", " 1", "NaN", "Infinity"})
    void rejectsInvalidInputsWithoutRounding(String input) {
        assertThatThrownBy(() -> Quantity.positive(input)).isInstanceOf(InvalidQuantity.class)
                .hasMessage("INVALID_QUANTITY");
    }

    @Test
    void rejectsMissingQuantity() {
        assertThatThrownBy(() -> Quantity.positive(null)).isInstanceOf(InvalidQuantity.class)
                .hasMessage("QUANTITY_REQUIRED");
    }

    @Test
    void acceptsTheInclusiveCeilingAndRejectsOverflow() {
        var maximum = Quantity.positive("999999999999.999");
        assertThat(maximum.decimal()).isEqualTo("999999999999.999");
        assertThatThrownBy(() -> Quantity.positive("1000000000000.000"))
                .isInstanceOf(InvalidQuantity.class).hasMessage("QUANTITY_LIMIT_EXCEEDED");
        assertThatThrownBy(() -> maximum.plus(Quantity.positive("0.001")))
                .isInstanceOf(InvalidQuantity.class).hasMessage("QUANTITY_LIMIT_EXCEEDED");
    }
}
