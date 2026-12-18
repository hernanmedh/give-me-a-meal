package com.givemeameal.proposals.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.ingredients.application.IngredientStore;
import com.givemeameal.pantry.application.StockStore;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.proposals.application.ProposalReview.DraftItem;
import com.givemeameal.proposals.application.ProposalStore.Selection;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class ProposalReviewTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-23T00:00:00Z"), ZoneOffset.UTC);
    private final OwnedPantry pantry = new OwnedPantry(UUID.randomUUID(), UUID.randomUUID());
    private final ProposalStore proposals = mock(ProposalStore.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final StockStore stock = mock(StockStore.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final IngredientStore ingredients = mock(IngredientStore.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final ProposalReview review = new ProposalReview(proposals, new IngredientCatalog(ingredients), stock, clock);
    private final Ingredient chicken = new Ingredient(UUID.randomUUID(), "Chicken");

    @Test
    void unresolvedItemsStayReviewableWithoutTouchingStock() {
        var candidate = new DraftItem(null, "ADD", null, "unknown", null, null, null, null, null);
        var proposal = review.create(pantry, List.of(candidate));

        assertThat(proposal.items().getFirst().issues())
                .containsExactlyInAnyOrder("INGREDIENT_UNKNOWN", "QUANTITY_REQUIRED", "UNIT_REQUIRED");
        verify(proposals).insert(pantry.pantryId(), proposal);
        verify(stock, never()).insert(any(), any());
        verify(stock, never()).updateBalance(any(), any());
    }

    @Test
    void automaticallySelectedTargetMustBeReviewedAgainWhenAnotherEntryAppears() {
        var freezer = entry(StockEntry.Location.FREEZER);
        var pantryEntry = entry(StockEntry.Location.PANTRY);
        when(ingredients.findVisible(pantry.pantryId(), chicken.id())).thenReturn(Optional.of(chicken));
        when(stock.list(pantry.pantryId(), chicken.id(), null, false, null, 2))
                .thenReturn(List.of(freezer), List.of(freezer, pantryEntry));
        var request = new DraftItem(null, "CONSUME", chicken.id(), null, "1", "g", null, null, null);
        var proposal = review.create(pantry, List.of(request));
        assertThat(proposal.items().getFirst().selection()).isEqualTo(Selection.AUTOMATIC);
        when(proposals.find(pantry.pantryId(), proposal.id())).thenReturn(Optional.of(proposal));
        when(stock.findActiveById(pantry.pantryId(), freezer.id())).thenReturn(Optional.of(freezer));

        var confirmation = new ConfirmProposal(proposals, stock, clock);
        assertThatThrownBy(() -> confirmation.execute(pantry, proposal.id(), 1, ignored -> "{}"))
                .isInstanceOf(ConfirmProposal.ItemRejected.class).hasMessage("TARGET_REQUIRED");
        verify(stock, never()).updateBalance(any(), any());
    }

    private StockEntry entry(StockEntry.Location location) {
        return new StockEntry(UUID.randomUUID(), new StockEntry.Key(chicken.id(), StockEntry.Unit.g, location, null),
                chicken.name(), Quantity.positive("5"), 1);
    }

    @Test
    void orderedItemsSeePriorStagedBalancesAndRecordEachChangeOnce() {
        var initial=entry(StockEntry.Location.PANTRY);
        var current=new java.util.concurrent.atomic.AtomicReference<>(initial);
        when(ingredients.findVisible(pantry.pantryId(),chicken.id())).thenReturn(Optional.of(chicken));
        when(stock.list(pantry.pantryId(),chicken.id(),null,false,null,2)).thenAnswer(ignored->List.of(current.get()));
        when(stock.findMatch(pantry.pantryId(),initial.key())).thenAnswer(ignored->Optional.of(current.get()));
        when(stock.findActiveById(pantry.pantryId(),initial.id())).thenAnswer(ignored->Optional.of(current.get()));
        org.mockito.Mockito.doAnswer(call->{current.set(call.getArgument(1));return null;}).when(stock).updateBalance(any(),any());
        var add=new DraftItem(null,"ADD",chicken.id(),null,"3","g","PANTRY",null,null);
        var consume=new DraftItem(null,"CONSUME",chicken.id(),null,"4","g",null,null,initial.id());
        var proposal=review.create(pantry,List.of(add,consume));
        when(proposals.find(pantry.pantryId(),proposal.id())).thenReturn(Optional.of(proposal));
        when(stock.appendProposalChange(any(),any(),any(),any(),any(),any(),any())).thenAnswer(ignored->UUID.randomUUID());
        new ConfirmProposal(proposals,stock,clock).execute(pantry,proposal.id(),1,result->{
            assertThat(result.changes()).extracting(ConfirmProposal.Applied::quantity).containsExactly("8.000","4.000");
            return "confirmed";
        });
        assertThat(current.get().quantity().decimal()).isEqualTo("4.000");
        verify(stock,org.mockito.Mockito.times(2)).updateBalance(any(),any());
        verify(proposals).updateLifecycle(org.mockito.ArgumentMatchers.eq(pantry.pantryId()),org.mockito.ArgumentMatchers.eq(proposal.id()),any(),org.mockito.ArgumentMatchers.eq("confirmed"));
    }
}
