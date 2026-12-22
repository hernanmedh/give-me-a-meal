package com.givemeameal.identity.application;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PantryProvisioning {
    private final Store ownership;

    public PantryProvisioning(Store ownership) {
        this.ownership = ownership;
    }

    @Transactional
    public OwnedPantry provision(AuthenticatedActor actor) {
        UUID ownerId = ownership.findOrCreateOwner(actor);
        return new OwnedPantry(ownerId, ownership.findOrCreatePantry(ownerId));
    }

    public record OwnedPantry(UUID ownerId, UUID pantryId) {}

    public interface Store {
        UUID findOrCreateOwner(AuthenticatedActor actor);
        UUID findOrCreatePantry(UUID ownerId);
    }
}
