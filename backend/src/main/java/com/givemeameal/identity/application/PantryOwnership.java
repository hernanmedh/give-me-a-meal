package com.givemeameal.identity.application;

import java.util.UUID;
import java.util.Optional;

public interface PantryOwnership {
    default Optional<UUID> findPantry(AuthenticatedActor actor) {
        return findOwnedPantry(actor).map(PantryProvisioning.OwnedPantry::pantryId);
    }

    Optional<PantryProvisioning.OwnedPantry> findOwnedPantry(AuthenticatedActor actor);
}
