package com.givemeameal.identity.application;

import java.util.UUID;
import java.util.Optional;

public interface PantryOwnership {
    UUID findOrCreateOwner(AuthenticatedActor actor);
    UUID findOrCreatePantry(UUID ownerId);
    Optional<UUID> findPantry(AuthenticatedActor actor);
    Optional<PantryProvisioning.OwnedPantry> findOwnedPantry(AuthenticatedActor actor);
}
