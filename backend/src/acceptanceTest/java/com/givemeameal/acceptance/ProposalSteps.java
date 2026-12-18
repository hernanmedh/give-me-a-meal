package com.givemeameal.acceptance;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

public class ProposalSteps {
    private final JsonMapper json = new JsonMapper();
    private final PantryAcceptanceServer server = new PantryAcceptanceServer();
    private String draftId;
    private JsonNode draft;

    @Given("an empty authenticated pantry for proposal review")
    public void start() {
        server.start();
    }

    @After("@proposal-review")
    public void stop() {
        server.close();
    }

    @When("I describe buying two avocados and 500 g of chicken")
    public void describe() throws Exception {
        draft = json.readTree(send("POST", "/proposals", """
                {"instruction":"I bought two avocados and 500 g of chicken"}
                """, 201));
        draftId = draft.path("id").asString();
    }

    @Then("the draft contains two resolved items and stock and history are empty")
    public void review() throws Exception {
        assertThat(draft.path("state").asString()).isEqualTo("PENDING");
        assertThat(draft.path("items").size()).isEqualTo(2);
        draft.path("items").forEach(item -> assertThat(item.path("issues").size()).isZero());
        empty();
    }

    @When("I confirm the draft twice")
    public void confirm() throws Exception {
        String path = "/proposals/" + draftId + "/confirmation";
        String request = "{\"expectedRevision\":1}";
        var result = json.readTree(send("POST", path, request, 200));
        var replay = json.readTree(send("POST", path, request, 200));
        assertThat(replay).isEqualTo(result);
    }

    @When("I cancel the draft")
    public void cancel() throws Exception {
        var result = json.readTree(send("POST", "/proposals/" + draftId + "/cancellation",
                "{\"expectedRevision\":1}", 200));
        assertThat(result.path("state").asString()).isEqualTo("CANCELLED");
    }

    @Then("stock and history are empty")
    public void empty() throws Exception {
        assertThat(items("/stock").size()).isZero();
        assertThat(items("/history").size()).isZero();
    }

    @Then("the two additions appear once in stock and history")
    public void applied() throws Exception {
        var inventory = items("/stock");
        assertThat(inventory.size()).isEqualTo(2);
        var quantities = new java.util.HashMap<String, String>();
        inventory.forEach(item -> quantities.put(item.path("ingredientName").asString(),
                item.path("quantity").asString()));
        assertThat(quantities).containsEntry("Avocado", "2.000").containsEntry("Chicken", "500.000");
        var history = items("/history");
        assertThat(history.size()).isEqualTo(2);
        history.forEach(event -> assertThat(event.path("source").asString()).isEqualTo("NATURAL_LANGUAGE"));
    }

    @When("I add 1 g of chicken and propose buying two avocados and discarding 2 g of chicken")
    public void proposeOverdraw() throws Exception {
        send("POST", "/stock/additions", """
                {"ingredientName":"chicken","quantity":"1","unit":"g"}
                """, 201);
        draft = json.readTree(send("POST", "/proposals", """
                {"instruction":"I bought two avocados and discarded 2 g of chicken"}
                """, 201));
        draftId = draft.path("id").asString();
    }

    @When("I try to confirm the invalid draft")
    public void rejectOverdraw() throws Exception {
        var response = json.readTree(send("POST", "/proposals/" + draftId + "/confirmation",
                "{\"expectedRevision\":1}", 409));
        assertThat(response.path("code").asString()).isEqualTo("INSUFFICIENT_STOCK");
        var saved = json.readTree(send("GET", "/proposals/" + draftId, null, 200));
        assertThat(saved.path("state").asString()).isEqualTo("PENDING");
    }

    @Then("only the original chicken and its manual addition remain")
    public void rolledBack() throws Exception {
        var inventory = items("/stock");
        assertThat(inventory.size()).isEqualTo(1);
        assertThat(inventory.get(0).path("ingredientName").asString()).isEqualTo("Chicken");
        assertThat(inventory.get(0).path("quantity").asString()).isEqualTo("1.000");
        var history = items("/history");
        assertThat(history.size()).isEqualTo(1);
        assertThat(history.get(0).path("source").asString()).isEqualTo("MANUAL");
    }

    private JsonNode items(String path) throws Exception {
        return json.readTree(send("GET", path, null, 200)).path("items");
    }

    String send(String method, String path, String body, int status) throws Exception {
        return server.sendAs("test-token", method, path, body, status);
    }

}
