package com.givemeameal.identity.adapter.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PantryOwnershipJpaRepository extends JpaRepository<PantryOwnershipEntity, UUID> {
    @Query("""
            select pantry.id as pantryId, owner.id as ownerId
            from PantryOwnershipEntity pantry join PantryOwnerEntity owner on owner.id = pantry.ownerId
            where owner.issuer = :issuer and owner.subject = :subject
            """)
    Optional<Ownership> findOwnedPantry(String issuer, String subject);

    interface Ownership {
        UUID getPantryId();
        UUID getOwnerId();
    }
}
