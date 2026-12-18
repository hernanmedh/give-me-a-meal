package com.givemeameal.ingredients.application;

import com.givemeameal.ingredients.application.IngredientCatalog.Ingredient;
import com.givemeameal.ingredients.application.IngredientCatalog.IngredientAlreadyKnown;
import com.givemeameal.ingredients.application.IngredientCatalog.Status;
import java.util.List;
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

class IngredientResolutionTest {
    private final IngredientStore store = mock(IngredientStore.class,
            withSettings().mockMaker(MockMakers.SUBCLASS));
    private final IngredientCatalog catalog = new IngredientCatalog(store);
    private final UUID pantryId = UUID.randomUUID();

    @Test
    void normalizesUnicodeAndSpacingBeforeResolvingTheSameCanonicalId() {
        var ingredient = new Ingredient(UUID.randomUUID(), "Spring onion");
        when(store.findByName(pantryId, "spring onion")).thenReturn(List.of(ingredient));
        when(store.findByName(pantryId, "scallion")).thenReturn(List.of(ingredient));

        assertThat(catalog.resolve(pantryId, "  Ｓｐｒｉｎｇ　ＯＮＩＯＮ "))
                .isEqualTo(catalog.resolve(pantryId, "SCALLION"));
        assertThat(catalog.resolve(pantryId, "scallion").status()).isEqualTo(Status.MATCHED);
    }

    @Test
    void reportsAmbiguityAndRejectsPrivateCreationWhenAnyCandidateExists() {
        var first = new Ingredient(UUID.randomUUID(), "Red pepper");
        var second = new Ingredient(UUID.randomUUID(), "Black pepper");
        when(store.findByName(pantryId, "pepper")).thenReturn(List.of(first, second));

        var resolution = catalog.resolve(pantryId, "pepper");
        assertThat(resolution.status()).isEqualTo(Status.AMBIGUOUS);
        assertThat(resolution.candidates()).containsExactly(first, second);
        assertThatThrownBy(() -> catalog.createPrivate(pantryId, "pepper"))
                .isInstanceOf(IngredientAlreadyKnown.class);
        verify(store, never()).insertPrivate(any(), any(), any());
    }

    @Test
    void explicitlyCreatesANameThatHasNoCandidates() {
        var created = new Ingredient(UUID.randomUUID(), "Garden mint");
        when(store.findByName(pantryId, "garden mint")).thenReturn(List.of());
        when(store.insertPrivate(pantryId, "Garden mint", "garden mint")).thenReturn(created);

        assertThat(catalog.resolve(pantryId, "  Garden mint ").status()).isEqualTo(Status.UNKNOWN);
        assertThat(catalog.createPrivate(pantryId, "  Garden mint ")).isEqualTo(created);
    }
}
