package com.givemeameal.acceptance;

import com.givemeameal.identity.adapter.persistence.PostgresPantryProvisioning;
import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.identity.application.PantryProvisioning;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

public class PantryOwnershipSteps {
    private final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    private PantryProvisioning provisioning;
    private TransactionTemplate transactions;
    private OwnedPantry firstAlicePantry;
    private OwnedPantry returningAlicePantry;
    private OwnedPantry bobPantry;

    @Before("@FR-008 and @pantry-provisioning")
    public void startDatabase() {
        postgres.start();
        var dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        provisioning = new PantryProvisioning(new PostgresPantryProvisioning(JdbcClient.create(dataSource)));
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @After("@FR-008 and @pantry-provisioning")
    public void stopDatabase() {
        postgres.stop();
    }

    @When("Alice provisions her pantry twice")
    public void aliceProvisionsTwice() {
        firstAlicePantry = provision("alice");
        returningAlicePantry = provision("alice");
    }

    @When("Bob provisions his pantry")
    public void bobProvisions() {
        bobPantry = provision("bob");
    }

    @Then("Alice receives the same pantry both times")
    public void samePantry() {
        assertThat(returningAlicePantry).isEqualTo(firstAlicePantry);
    }

    @Then("Bob receives a different pantry")
    public void differentPantry() {
        assertThat(bobPantry.pantryId()).isNotEqualTo(firstAlicePantry.pantryId());
        assertThat(bobPantry.ownerId()).isNotEqualTo(firstAlicePantry.ownerId());
    }

    private OwnedPantry provision(String subject) {
        return transactions.execute(status ->
                provisioning.provision(new AuthenticatedActor("https://issuer.example", subject)));
    }
}
