package com.givemeameal.acceptance;

import com.givemeameal.support.PostgresRecipeSupport;
import java.util.UUID;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

public class RecipeBrowseSteps {
    private PostgresRecipeSupport server;
    private UUID recipeId;
    private JsonNode detail;

    @Given("a published recipe for two servings")
    public void publishedRecipe() throws Exception {
        server = new PostgresRecipeSupport();
        server.start();
        server.hidePublishedRecipes();
        recipeId = server.publishedRecipe("Fixture chicken");
    }

    @When("the cook browses and opens the recipe")
    public void opensRecipe() {
        var list = server.recipe("cook", "");
        assertThat(list.status()).isEqualTo(200);
        assertThat(list.json().path("items").get(0).path("id").asString()).isEqualTo(recipeId.toString());
        var result = server.recipe("cook", "/" + recipeId);
        assertThat(result.status()).isEqualTo(200);
        detail = result.json();
    }

    @Then("the recipe lists the curated ingredients and instructions")
    public void showsRecipe() {
        assertThat(detail.path("servings").asInt()).isEqualTo(2);
        assertThat(detail.path("ingredients").get(0).path("name").asString()).isEqualTo("Chicken");
        assertThat(detail.path("steps").get(0).path("instruction").asString()).isEqualTo("Cook the chicken.");
    }

    @After
    public void close() {
        if (server != null) server.close();
    }
}
