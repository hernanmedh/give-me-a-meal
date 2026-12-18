package com.givemeameal.acceptance;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

public class AddAndViewSteps {
    private final PantryAcceptanceServer server = new PantryAcceptanceServer();
    private final JsonMapper json = new JsonMapper();
    private JsonNode stockBefore;
    private JsonNode historyBefore;

    @Given("an empty authenticated pantry for stock entry")
    public void start() throws Exception {
        server.start();
        assertThat(get("/stock").size()).isZero();
    }

    @After("@stock-add-and-view")
    public void stop() {
        server.close();
    }

    @When("I add 0.001 g and then 0.009 g of chicken with no location or expiry")
    public void addExactAmounts() throws Exception {
        server.sendAs("alice", "POST", "/stock/additions",
                "{\"ingredientName\":\"chicken\",\"quantity\":\"0.001\",\"unit\":\"g\"}", 201);
        server.sendAs("alice", "POST", "/stock/additions",
                "{\"ingredientName\":\"chicken\",\"quantity\":\"0.009\",\"unit\":\"g\"}", 200);
    }

    @When("I add 500 g of chicken in the freezer with an elapsed expiry")
    public void addExpired() throws Exception {
        server.sendAs("alice", "POST", "/stock/additions", """
                {"ingredientName":"chicken","quantity":"500","unit":"g",
                 "location":"FREEZER","expiryDate":"2000-01-01"}
                """, 201);
    }

    @Then("the unspecified balance is 0.010 g and the freezer balance is 500.000 g and expired")
    public void verifyStock() throws Exception {
        var unspecified = get("/stock?location=UNSPECIFIED");
        assertThat(unspecified.size()).isEqualTo(1);
        assertThat(unspecified.get(0).path("quantity").asString()).isEqualTo("0.010");
        assertThat(unspecified.get(0).path("unit").asString()).isEqualTo("g");
        var freezer = get("/stock?location=FREEZER");
        assertThat(freezer.size()).isEqualTo(1);
        assertThat(freezer.get(0).path("quantity").asString()).isEqualTo("500.000");
        assertThat(freezer.get(0).path("expired").asBoolean()).isTrue();
        stockBefore = get("/stock");
        historyBefore = get("/history");
        assertThat(historyBefore.size()).isEqualTo(3);
    }

    @When("I attempt an addition smaller than 0.001 g")
    public void rejectPrecision() throws Exception {
        var problem = json.readTree(server.sendAs("alice", "POST", "/stock/additions",
                "{\"ingredientName\":\"chicken\",\"quantity\":\"0.0001\",\"unit\":\"g\"}", 422));
        assertThat(problem.path("code").asString()).isEqualTo("INVALID_QUANTITY");
    }

    @Then("the stock and history from the three successful additions are unchanged")
    public void unchanged() throws Exception {
        assertThat(get("/stock")).isEqualTo(stockBefore);
        assertThat(get("/history")).isEqualTo(historyBefore);
    }

    private JsonNode get(String path) throws Exception {
        return json.readTree(server.sendAs("alice", "GET", path, null, 200)).path("items");
    }
}
