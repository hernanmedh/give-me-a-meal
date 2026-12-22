package com.givemeameal.identity.adapter.persistence;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryOwnership;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import java.util.UUID;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PostgresPantryOwnership implements PantryOwnership {
    private final JdbcClient jdbc;

    public PostgresPantryOwnership(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UUID> findPantry(AuthenticatedActor actor) {
        return findOwnedPantry(actor).map(OwnedPantry::pantryId);
    }

    @Override
    public Optional<OwnedPantry> findOwnedPantry(AuthenticatedActor actor) {
        return jdbc.sql("""
                SELECT p.id, o.id AS owner_id FROM pantry p JOIN pantry_owner o ON p.owner_id = o.id
                WHERE o.issuer = :issuer AND o.subject = :subject
                """).param("issuer", actor.issuer()).param("subject", actor.subject())
                .query((row, index) -> new OwnedPantry(row.getObject("owner_id", UUID.class),
                        row.getObject("id", UUID.class))).optional();
    }

    @Override
    public UUID findOrCreateOwner(AuthenticatedActor actor) {
        jdbc.sql("""
                INSERT INTO pantry_owner (id, issuer, subject) VALUES (:id, :issuer, :subject)
                ON CONFLICT (issuer, subject) DO NOTHING
                """)
                .param("id", UUID.randomUUID()).param("issuer", actor.issuer())
                .param("subject", actor.subject()).update();

        return jdbc.sql("SELECT id FROM pantry_owner WHERE issuer = :issuer AND subject = :subject")
                .param("issuer", actor.issuer()).param("subject", actor.subject())
                .query(UUID.class).single();
    }

    @Override
    public UUID findOrCreatePantry(UUID ownerId) {
        jdbc.sql("""
                INSERT INTO pantry (id, owner_id) VALUES (:id, :ownerId)
                ON CONFLICT (owner_id) DO NOTHING
                """)
                .param("id", UUID.randomUUID()).param("ownerId", ownerId).update();

        return jdbc.sql("SELECT id FROM pantry WHERE owner_id = :ownerId")
                .param("ownerId", ownerId).query(UUID.class).single();
    }
}
