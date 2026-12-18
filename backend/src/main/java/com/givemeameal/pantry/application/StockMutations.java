package com.givemeameal.pantry.application;

import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockAdjustment;
import com.givemeameal.pantry.domain.StockEntry;
import java.util.UUID;

/** Shared stock commands. Caller owns the pantry lock, audit append and transaction. */
public final class StockMutations {
    private final StockStore stock;
    public StockMutations(StockStore stock) { this.stock = stock; }

    public StockAdjustment.Change add(UUID pantry, StockEntry.Key key, String name, Quantity amount) {
        amount.requirePositive();
        var before = stock.findMatch(pantry, key).orElse(null);
        StockEntry after;
        if (before == null) {
            after = new StockEntry(UUID.randomUUID(), key, name, amount, 1);
            stock.insert(pantry, after);
        } else {
            after = before.add(amount);
            stock.updateBalance(pantry, after);
        }
        return new StockAdjustment.Change(before, after, amount.value());
    }

    public StockAdjustment.Change deduct(UUID pantry, StockEntry current, StockEntry.Key reviewed,
                                         StockEntry.Unit unit, Quantity amount) {
        var change = StockAdjustment.deduct(current, reviewed, unit, amount);
        stock.updateBalance(pantry, change.after());
        return change;
    }
}
