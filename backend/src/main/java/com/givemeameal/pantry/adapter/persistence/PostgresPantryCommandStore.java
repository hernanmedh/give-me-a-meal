package com.givemeameal.pantry.adapter.persistence;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import com.givemeameal.pantry.application.PantryCommandExecutor.PantryNotFound;
import com.givemeameal.pantry.application.PantryCommandStore;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
public class PostgresPantryCommandStore implements PantryCommandStore {
    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;

    public PostgresPantryCommandStore(JdbcClient jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        transactions = new TransactionTemplate(transactionManager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public <T> T inLockedTransaction(OwnedPantry pantry, Supplier<T> operation) {
        return transactions.execute(status -> {
            jdbc.sql("SELECT id FROM pantry WHERE id = :pantryId AND owner_id = :ownerId FOR UPDATE")
                    .param("pantryId", pantry.pantryId()).param("ownerId", pantry.ownerId())
                    .query(UUID.class).optional().orElseThrow(PantryNotFound::new);
            return operation.get();
        });
    }

    @Override
    public Optional<Receipt> find(UUID pantryId, UUID commandId) {
        return jdbc.sql("""
                SELECT fingerprint, response_status, response_body
                FROM pantry_command_receipt WHERE pantry_id = :pantryId AND command_id = :commandId
                """)
                .param("pantryId", pantryId).param("commandId", commandId)
                .query((row, index) -> new Receipt(row.getBytes("fingerprint"),
                        new CommandResponse(row.getInt("response_status"), row.getString("response_body"))))
                .optional();
    }

    @Override
    public void save(UUID pantryId, UUID commandId, byte[] fingerprint, CommandResponse response) {
        jdbc.sql("""
                INSERT INTO pantry_command_receipt (pantry_id, command_id, fingerprint, response_status, response_body)
                VALUES (:pantryId, :commandId, :fingerprint, :responseStatus, :responseBody)
                """)
                .param("pantryId", pantryId).param("commandId", commandId)
                .param("fingerprint", fingerprint).param("responseStatus", response.status())
                .param("responseBody", response.body()).update();
    }
}
