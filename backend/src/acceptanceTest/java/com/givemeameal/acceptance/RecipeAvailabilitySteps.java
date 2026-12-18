package com.givemeameal.acceptance;

import com.givemeameal.support.PostgresRecipeSupport;
import java.util.UUID;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

public class RecipeAvailabilitySteps {
    private PostgresRecipeSupport server;
    private UUID recipeId;
    private JsonNode cook;
    private JsonNode second;
    private long events;

    @Given("a published recipe requiring 500 grams of chicken")
    public void publishedRecipe() throws Exception {
        server = new PostgresRecipeSupport();
        server.start();
        recipeId = server.publishedRecipe("Fixture chicken");
    }

    @Given("the cook has 300 grams of chicken while a second cook has none")
    public void pantryStock() {
        server.add("cook", "Chicken", "300", "g");
        events = server.count("pantry_inventory_event", "cook");
    }

    @When("each cook compares the recipe with their pantry")
    public void compare() {
        var path = "/" + recipeId + "/availability";
        cook = server.recipe("cook", path).expect(200).json().path("items").get(0);
        second = server.recipe("second", path).expect(200).json().path("items").get(0);
    }

    @Then("the first cook needs 200 grams and the second cook needs 500 grams")
    public void shortages() {
        assertThat(cook.path("status").asString()).isEqualTo("PARTLY_AVAILABLE");
        assertThat(cook.path("shortageQuantity").asString()).isEqualTo("200.000");
        assertThat(second.path("status").asString()).isEqualTo("MISSING");
        assertThat(second.path("shortageQuantity").asString()).isEqualTo("500.000");
    }

    @Then("comparison leaves the inventory history intact")
    public void historyUnchanged() {
        assertThat(server.count("pantry_inventory_event", "cook")).isEqualTo(events);
    }

    @After
    public void close() {
        if (server != null) server.close();
    }
}
