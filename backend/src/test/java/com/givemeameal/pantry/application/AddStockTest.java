package com.givemeameal.pantry.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.ingredients.application.IngredientStore;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class AddStockTest {
    private final IngredientStore ingredients = mock(IngredientStore.class,
            withSettings().mockMaker(MockMakers.SUBCLASS));
    private final StockStore stock = mock(StockStore.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final Instant now = Instant.parse("2026-11-22T23:30:00Z");
    private final AddStock addition = new AddStock(new IngredientCatalog(ingredients), stock,
            Clock.fixed(now, ZoneOffset.UTC));
    private final OwnedPantry pantry = new OwnedPantry(UUID.randomUUID(), UUID.randomUUID());
    private final Ingredient chicken = new Ingredient(UUID.randomUUID(), "Chicken");
    private final Key key = new Key(chicken.id(), Unit.g, null, null);

    @Test
    void matchesUnspecifiedFieldsAndRecordsTheExactDelta() {
        var amount = Quantity.positive("0.002");
        var before = new StockEntry(UUID.randomUUID(), key, chicken.name(), Quantity.positive("0.999"), 1);
        var after = new StockEntry(before.id(), key, chicken.name(), Quantity.positive("1.001"), 2);
        var eventId = UUID.randomUUID();
        when(ingredients.findByName(pantry.pantryId(), "chicken")).thenReturn(List.of(chicken));
        when(stock.findMatch(pantry.pantryId(), key)).thenReturn(Optional.of(before));
        when(stock.pantryZone(pantry.pantryId())).thenReturn(ZoneId.of("Europe/Berlin"));
        when(stock.appendAddition(pantry.pantryId(), pantry.ownerId(), before, after, amount, now)).thenReturn(eventId);

        var result = addition.execute(pantry, null, "CHICKEN", amount, Unit.g, null, null);

        assertThat(result).isEqualTo(new AddStock.Result(false, after, eventId, LocalDate.parse("2026-11-23")));
        verify(stock).updateBalance(pantry.pantryId(), after);
        verify(stock, never()).insert(any(), any());
    }

    @Test
    void overflowDoesNotWriteABalanceOrEvent() {
        var maximum = new StockEntry(UUID.randomUUID(), key, chicken.name(), Quantity.positive("999999999999.999"), 1);
        when(ingredients.findVisible(pantry.pantryId(), chicken.id())).thenReturn(Optional.of(chicken));
        when(stock.findMatch(pantry.pantryId(), key)).thenReturn(Optional.of(maximum));

        assertThatThrownBy(() -> addition.execute(pantry, chicken.id(), null,
                Quantity.positive("0.001"), Unit.g, null, null))
                .isInstanceOf(Quantity.InvalidQuantity.class).hasMessage("QUANTITY_LIMIT_EXCEEDED");

        verify(stock, never()).insert(any(), any());
        verify(stock, never()).updateBalance(any(), any());
        verify(stock, never()).appendAddition(any(), any(), any(), any(), any(), any());
    }

    @Test
    void createsAnEntryAndEventForAnUnmatchedKey() {
        var amount = Quantity.positive("2");
        var eventId = UUID.randomUUID();
        when(ingredients.findVisible(pantry.pantryId(), chicken.id())).thenReturn(Optional.of(chicken));
        when(stock.findMatch(pantry.pantryId(), key)).thenReturn(Optional.empty());
        when(stock.pantryZone(pantry.pantryId())).thenReturn(ZoneOffset.UTC);
        when(stock.appendAddition(eq(pantry.pantryId()), eq(pantry.ownerId()), eq(null),
                any(), eq(amount), eq(now))).thenReturn(eventId);

        var result = addition.execute(pantry, chicken.id(), null, amount, Unit.g, null, null);

        assertThat(result.created()).isTrue();
        assertThat(result.eventId()).isEqualTo(eventId);
        assertThat(result.stock().key()).isEqualTo(key);
        assertThat(result.stock().quantity()).isEqualTo(amount);
        verify(stock).insert(pantry.pantryId(), result.stock());
        verify(stock).appendAddition(pantry.pantryId(), pantry.ownerId(), null, result.stock(), amount, now);
    }
}
