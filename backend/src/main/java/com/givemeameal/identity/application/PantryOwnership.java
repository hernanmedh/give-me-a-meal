package com.givemeameal.identity.application;

import java.util.UUID;

public interface PantryOwnership {
    UUID findOrCreateOwner(AuthenticatedActor actor);
    UUID findOrCreatePantry(UUID ownerId);
}
