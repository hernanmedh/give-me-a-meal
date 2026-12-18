package com.givemeameal.pantry.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public interface PantryCommandStore {
    <T> T inLockedTransaction(OwnedPantry pantry, Supplier<T> operation);
    Optional<Receipt> find(UUID pantryId, UUID commandId);
    void save(UUID pantryId, UUID commandId, byte[] fingerprint, CommandResponse response);

    record Receipt(byte[] fingerprint, CommandResponse response) {}
}
