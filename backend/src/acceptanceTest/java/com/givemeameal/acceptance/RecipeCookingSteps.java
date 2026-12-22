package com.givemeameal.acceptance;

import com.givemeameal.support.PostgresRecipeSupport;
import com.givemeameal.support.PostgresPantrySupport.Response;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

public class RecipeCookingSteps {
    private PostgresRecipeSupport server;
    private UUID recipe;
    private UUID pantry;
    private String version;
    private UUID previewId;
    private UUID confirmationKey;
    private JsonNode preview;
    private Response confirmation;

    @Given("a cooking recipe requiring 500 grams of chicken and 300 grams in the pantry")
    public void prepare() throws Exception {
        server = new PostgresRecipeSupport();
        server.start();
        recipe = server.publishedRecipe("Fixture chicken");
        server.add("cook", "Chicken", "300", "g");
        pantry = server.pantry("cook");
        version = server.recipe("cook", "/" + recipe).expect(200).json().path("recipeVersion").asString();
    }

    @When("the cook taps Made it")
    public void preview() {
        previewId = UUID.randomUUID();
        preview = server.cook("cook", recipe, pantry, version, previewId, null).expect(200).json();
        confirmationKey = UUID.fromString(preview.path("confirmationKey").asString());
    }

    @Then("the recipe shows a shortage and leaves the pantry intact")
    public void shortage() {
        assertThat(preview.path("outcome").asString()).isEqualTo("CONFIRMATION_REQUIRED");
        assertThat(preview.path("totals").get(0).path("missing").asString()).isEqualTo("200.000");
        assertThat(server.count("pantry_inventory_event", "cook")).isEqualTo(1);
    }

    @When("the cook confirms the cooking preview")
    public void confirm() {
        confirmation = server.cook("cook", recipe, pantry, version, confirmationKey, previewId).expect(200);
    }

    @When("the cook retries the same confirmation")
    public void retry() {
        var replay = server.cook("cook", recipe, pantry, version, confirmationKey, previewId).expect(200);
        assertThat(replay.body()).isEqualTo(confirmation.body());
    }

    @Then("the recipe is recorded with 300 grams deducted")
    public void recorded() {
        assertThat(confirmation.json().path("outcome").asString()).isEqualTo("APPLIED");
        assertThat(confirmation.json().path("deductions").get(0).path("quantity").asString()).isEqualTo("300.000");
        assertThat(server.count("pantry_inventory_event", "cook")).isEqualTo(2);
    }

    @When("another session adds 50 grams of chicken")
    public void addStockDuringReview() {
        server.add("cook", "Chicken", "50", "g");
    }

    @Then("a fresh preview offers to deduct 350 grams and no cooking event is written")
    public void renewedPreview() {
        var result = confirmation.json();
        assertThat(result.path("outcome").asString()).isEqualTo("CONFIRMATION_REQUIRED");
        assertThat(result.path("totals").get(0).path("deduct").asString()).isEqualTo("350.000");
        assertThat(server.count("pantry_inventory_event", "cook")).isEqualTo(2);
    }

    @After
    public void close() {
        if (server != null) server.close();
    }
}
