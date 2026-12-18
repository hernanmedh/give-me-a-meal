package com.givemeameal.pantry.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

public record Quantity(BigDecimal value) {
    private static final BigDecimal MAX = new BigDecimal("999999999999.999");
    private static final Pattern PLAIN_DECIMAL = Pattern.compile("-?[0-9]+(?:[.][0-9]+)?");

    public Quantity {
        if (value.signum() < 0) {
            throw new InvalidQuantity("INVALID_QUANTITY");
        }
        if (value.compareTo(MAX) > 0) {
            throw new InvalidQuantity("QUANTITY_LIMIT_EXCEEDED");
        }
        try {
            value = value.setScale(3, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new InvalidQuantity("INVALID_QUANTITY");
        }
    }

    public static Quantity positive(String input) {
        return parse(input).requirePositive();
    }

    public static Quantity parse(String input) {
        if (input == null) {
            throw new InvalidQuantity("QUANTITY_REQUIRED");
        }
        if (!PLAIN_DECIMAL.matcher(input).matches()) {
            throw new InvalidQuantity("INVALID_QUANTITY");
        }
        return new Quantity(new BigDecimal(input));
    }

    public Quantity requirePositive() {
        if (value.signum() == 0) {
            throw new InvalidQuantity("INVALID_QUANTITY");
        }
        return this;
    }

    public Quantity plus(Quantity other) {
        return new Quantity(value.add(other.value));
    }

    public String decimal() {
        return value.toPlainString();
    }

    public static final class InvalidQuantity extends RuntimeException {
        public InvalidQuantity(String code) {
            super(code);
        }
    }
}
