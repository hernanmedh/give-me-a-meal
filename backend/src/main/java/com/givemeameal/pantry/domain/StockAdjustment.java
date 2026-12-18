package com.givemeameal.pantry.domain;

import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.math.BigDecimal;

public final class StockAdjustment {
    private StockAdjustment() {}

    public static Change deduct(StockEntry current, Key reviewedKey, Unit requestedUnit, Quantity amount) {
        if (!current.key().equals(reviewedKey)) {
            throw new Rejected("TARGET_CHANGED", current);
        }
        requireUnit(current, requestedUnit);
        amount.requirePositive();
        if (amount.value().compareTo(current.quantity().value()) > 0) {
            throw new Rejected("INSUFFICIENT_STOCK", current);
        }
        var remaining = new Quantity(current.quantity().value().subtract(amount.value()));
        return change(current, revise(current, current.key(), current.ingredientName(), remaining));
    }

    public static Change set(StockEntry current, long expectedRevision, Unit requestedUnit, Quantity balance) {
        requireRevision(current, expectedRevision);
        requireUnit(current, requestedUnit);
        return change(current, revise(current, current.key(), current.ingredientName(), balance));
    }

    public static Correction correct(StockEntry current, long expectedRevision, Key correctedKey,
                                     String ingredientName, Quantity replacement, StockEntry match) {
        requireRevision(current, expectedRevision);
        if (current.key().unit() != correctedKey.unit() && replacement == null) {
            throw new Rejected("QUANTITY_REQUIRED", current);
        }
        Quantity balance = replacement == null ? current.quantity() : replacement;
        StockEntry corrected = revise(current, correctedKey, ingredientName, balance);
        Change correction = change(current, corrected);
        if (match == null || match.id().equals(current.id())) {
            return new Correction(correction, null);
        }
        if (!match.key().equals(correctedKey)) {
            throw new IllegalArgumentException("Merge target must have the corrected key");
        }
        return new Correction(correction, change(match, match.add(balance)));
    }

    private static void requireRevision(StockEntry current, long expected) {
        if (current.revision() != expected) {
            throw new Rejected("STALE_REVISION", current);
        }
    }

    private static void requireUnit(StockEntry current, Unit requested) {
        if (current.key().unit() != requested) {
            throw new Rejected("UNIT_MISMATCH", current);
        }
    }

    private static StockEntry revise(StockEntry current, Key key, String name, Quantity quantity) {
        return new StockEntry(current.id(), key, name, quantity, current.revision() + 1);
    }

    private static Change change(StockEntry before, StockEntry after) {
        BigDecimal delta = before.key().unit() == after.key().unit()
                ? after.quantity().value().subtract(before.quantity().value()) : null;
        return new Change(before, after, delta);
    }

    public record Change(StockEntry before, StockEntry after, BigDecimal delta) {}
    public record Correction(Change correction, Change mergeTarget) {}

    public static final class Rejected extends RuntimeException {
        private final StockEntry current;

        public Rejected(String code, StockEntry current) {
            super(code);
            this.current = current;
        }

        public StockEntry current() {
            return current;
        }
    }
}
