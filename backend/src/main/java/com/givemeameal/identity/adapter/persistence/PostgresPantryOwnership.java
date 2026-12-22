package com.givemeameal.identity.adapter.persistence;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryOwnership;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
class PostgresPantryOwnership implements PantryOwnership {
    private final PantryOwnershipJpaRepository pantries;

    @Override
    public Optional<OwnedPantry> findOwnedPantry(AuthenticatedActor actor) {
        return pantries.findOwnedPantry(actor.issuer(), actor.subject())
                .map(pantry -> new OwnedPantry(pantry.getOwnerId(), pantry.getPantryId()));
    }
}
