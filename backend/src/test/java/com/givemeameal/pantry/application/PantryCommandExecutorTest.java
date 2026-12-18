package com.givemeameal.pantry.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandConflict;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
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

class PantryCommandExecutorTest {
    private final PantryCommandStore store = mock(PantryCommandStore.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final PantryCommandExecutor executor = new PantryCommandExecutor(store);
    private final OwnedPantry pantry = new OwnedPantry(UUID.randomUUID(), UUID.randomUUID());
    private final UUID key = UUID.randomUUID();
    private final byte[] fingerprint = new byte[32];
    private final CommandResponse response = new CommandResponse(201, "{\"quantity\":\"1.000\"}");

    @BeforeEach
    void executeInTransaction() {
        when(store.inLockedTransaction(eq(pantry), any())).thenAnswer(call ->
                call.<Supplier<?>>getArgument(1).get());
    }

    @Test
    void recordsTheSuccessfulResult() {
        assertThat(executor.execute(pantry, key, fingerprint, () -> response)).isEqualTo(response);
        verify(store).save(pantry.pantryId(), key, fingerprint, response);
    }

    @Test
    void replaysWithoutExecutingTheMutation() {
        when(store.find(pantry.pantryId(), key)).thenReturn(Optional.of(
                new PantryCommandStore.Receipt(fingerprint.clone(), response)));
        assertThat(executor.execute(pantry, key, fingerprint, this::unexpectedMutation)).isEqualTo(response);
        verify(store, never()).save(any(), any(), any(), any());
    }

    @Test
    void rejectsTheSameKeyWithAnotherFingerprint() {
        byte[] different = fingerprint.clone();
        different[0] = 1;
        when(store.find(pantry.pantryId(), key)).thenReturn(Optional.of(
                new PantryCommandStore.Receipt(different, response)));
        assertThatThrownBy(() -> executor.execute(pantry, key, fingerprint, this::unexpectedMutation))
                .isInstanceOf(CommandConflict.class);
        verify(store, never()).save(any(), any(), any(), any());
    }

    @Test
    void leavesTheKeyAvailableAfterARejectedMutation() {
        assertThatThrownBy(() -> executor.execute(pantry, key, fingerprint, () -> {
            throw new IllegalStateException("mutation rejected");
        })).isInstanceOf(IllegalStateException.class);
        verify(store, never()).save(any(), any(), any(), any());
    }

    private CommandResponse unexpectedMutation() {
        throw new AssertionError("A committed command must not execute again");
    }
}
