package com.givemeameal.pantry;

import com.givemeameal.identity.adapter.persistence.PostgresPantryProvisioning;
import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryProvisioning;
import com.givemeameal.pantry.adapter.persistence.PostgresPantryCommandStore;
import com.givemeameal.pantry.application.PantryCommandExecutor;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PantryCommandStoreIT {
    @Test
    void rollsBackARejectedMutationAndReplaysTheCommittedResult() {
        try (var postgres = new PostgreSQLContainer("postgres:17")) {
            postgres.start();
            var dataSource = new DriverManagerDataSource(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            Flyway.configure().dataSource(dataSource).load().migrate();
            var jdbc = JdbcClient.create(dataSource);
            var transactionManager = new DataSourceTransactionManager(dataSource);
            var provisioning = new PantryProvisioning(new PostgresPantryProvisioning(jdbc));
            var pantry = new TransactionTemplate(transactionManager).execute(status ->
                    provisioning.provision(new AuthenticatedActor("https://issuer.example", "alice")));
            var executor = new PantryCommandExecutor(new PostgresPantryCommandStore(jdbc, transactionManager));
            var key = UUID.randomUUID();
            var fingerprint = new byte[32];

            assertThatThrownBy(() -> executor.execute(pantry, key, fingerprint, () -> {
                jdbc.sql("UPDATE pantry SET time_zone = 'Europe/Berlin' WHERE id = :id")
                        .param("id", pantry.pantryId()).update();
                throw new IllegalStateException("reject after writing");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(jdbc.sql("SELECT time_zone FROM pantry WHERE id = :id")
                    .param("id", pantry.pantryId()).query(String.class).single()).isEqualTo("UTC");
            assertThat(jdbc.sql("SELECT COUNT(*) FROM pantry_command_receipt")
                    .query(Long.class).single()).isZero();

            var expected = new CommandResponse(201, "{\"result\":\"committed\"}");
            assertThat(executor.execute(pantry, key, fingerprint, () -> expected)).isEqualTo(expected);
            assertThat(executor.execute(pantry, key, fingerprint, () -> {
                throw new AssertionError("Replay executed the mutation again");
            })).isEqualTo(expected);
            assertThat(jdbc.sql("SELECT COUNT(*) FROM pantry_command_receipt")
                    .query(Long.class).single()).isEqualTo(1);
        }
    }
}
