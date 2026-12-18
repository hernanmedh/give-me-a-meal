package com.givemeameal.pantry.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import java.security.MessageDigest;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public class PantryCommandExecutor {
    private final PantryCommandStore store;

    public PantryCommandExecutor(PantryCommandStore store) {
        this.store = store;
    }

    public CommandResponse execute(OwnedPantry pantry, UUID commandId, byte[] fingerprint,
                                   Supplier<CommandResponse> mutation) {
        Objects.requireNonNull(commandId, "Command ID is required");
        if (fingerprint == null || fingerprint.length != 32) {
            throw new IllegalArgumentException("A SHA-256 command fingerprint is required");
        }
        return store.inLockedTransaction(pantry, () -> {
            var receipt = findReceipt(pantry, commandId, fingerprint);
            if (receipt.isPresent()) {
                return receipt.get();
            }

            var response = Objects.requireNonNull(mutation.get());
            store.save(pantry.pantryId(), commandId, fingerprint, response);
            return response;
        });
    }

    public Optional<CommandResponse> replay(OwnedPantry pantry, UUID commandId, byte[] fingerprint) {
        return store.inLockedTransaction(pantry, () -> findReceipt(pantry, commandId, fingerprint));
    }

    private Optional<CommandResponse> findReceipt(OwnedPantry pantry, UUID commandId, byte[] fingerprint) {
        return store.find(pantry.pantryId(), commandId).map(saved -> {
            if (!MessageDigest.isEqual(saved.fingerprint(), fingerprint)) {
                throw new CommandConflict();
            }
            return saved.response();
        });
    }

    public record CommandResponse(int status, String body) {
        public CommandResponse {
            if (status < 200 || status >= 300) {
                throw new IllegalArgumentException("Receipts require a successful response");
            }
            Objects.requireNonNull(body, "Response body is required");
        }
    }

    public static final class CommandConflict extends RuntimeException {}
    public static final class PantryNotFound extends RuntimeException {}
}
