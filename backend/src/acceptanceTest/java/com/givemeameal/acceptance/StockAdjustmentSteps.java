package com.givemeameal.acceptance;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

public class StockAdjustmentSteps {
    private final PantryAcceptanceServer server = new PantryAcceptanceServer();
    private final JsonMapper json = new JsonMapper();
    private final Map<String, String> ids = new HashMap<>();
    private final Map<String, JsonNode> originalEvents = new HashMap<>();
    private final List<JsonNode> history = new ArrayList<>();
    private final List<String> roots = new ArrayList<>();
    private JsonNode conflict;
    private JsonNode forbidden;

    @Given("Alice owns freezer entries A for chicken with 200 g, B for turkey with 500 g, and C for duck with 300 g")
    public void seed() throws Exception {
        server.start();
        add("A", "chicken", "200");
        add("B", "turkey", "500");
        add("C", "duck", "300");
    }

    @After("@FR-004 and @FR-007 and @FR-008")
    public void stop() {
        server.close();
    }

    @Given("all three entries have the same expiry date")
    public void matchingExpiry() throws Exception {
        var items = get("alice", "/stock").path("items");
        assertThat(items.size()).isEqualTo(3);
        items.forEach(item -> assertThat(item.path("expiryDate").asString()).isEqualTo("2026-11-30"));
    }

    @Given("Alice has recorded the IDs and snapshots of the three original addition events")
    public void rememberEvents() throws Exception {
        get("alice", "/history").path("items").forEach(event ->
                originalEvents.put(event.path("eventId").asString(), event));
        assertThat(originalEvents).hasSize(3);
    }

    @When("Alice corrects A to turkey")
    public void firstMerge() throws Exception {
        correct("A", "turkey", 1);
    }

    @When("Alice corrects B to duck")
    public void secondMerge() throws Exception {
        correct("B", "duck", 2);
    }

    @Then("Alice sees only C with 1000.000 g of duck in available stock")

    public void balance() throws Exception {
        var items = get("alice", "/stock").path("items");
        assertThat(items.size()).isEqualTo(1);
        var item = items.get(0);
        assertThat(item.path("id").asString()).isEqualTo(ids.get("C"));
        assertThat(item.path("ingredientName").asString()).isEqualTo("Duck");
        assertThat(item.path("unit").asString()).isEqualTo("g");
        assertThat(item.path("quantity").asString()).isEqualTo("1000.000");
    }

    @When("Alice opens history for {string} with a page size of 2 and follows every cursor")
    public void loadHistory(String entry) throws Exception {
        String path = "/stock/" + ids.get(entry) + "/history?limit=2";
        String cursor = null;
        do {
            var page = get("alice", path + (cursor == null ? "" : "&cursor=" + cursor));
            roots.add(page.path("resolvedStockId").asString());
            page.path("items").forEach(history::add);
            cursor = page.path("nextCursor").isTextual() ? page.path("nextCursor").asString() : null;
            assertThat(roots.size()).isLessThanOrEqualTo(4);
        } while (cursor != null);
    }

    @Then("the history resolves to C on every page")
    public void roots() {
        assertThat(roots).hasSize(4).containsOnly(ids.get("C"));
    }

    @Then("the events appear once each in this order:")
    public void eventOrder(DataTable table) {
        var expected = table.asMaps();
        assertThat(history).hasSize(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            assertThat(history.get(i).path("action").asString()).isEqualTo(expected.get(i).get("action"));
            assertThat(history.get(i).path("originalStockId").asString())
                    .isEqualTo(ids.get(expected.get(i).get("original entry")));
        }
        assertThat(history.stream().map(event -> event.path("eventId").asString()).toList()).doesNotHaveDuplicates();
    }

    @Then("the earlier merge still records A as source and B as target and result")
    public void earlierMerge() {
        assertMerge(history.get(2), "A", "B");
    }

    @Then("the later merge records B as source and C as target and result")
    public void laterMerge() {
        assertMerge(history.get(0), "B", "C");
    }

    @Then("the three addition events retain their original event IDs, entry IDs, and snapshots")
    public void snapshots() {
        assertThat(history.stream().filter(event -> "ADD".equals(event.path("action").asString())).toList())
                .containsExactlyInAnyOrderElementsOf(originalEvents.values());
    }

    @When("Alice submits a deduction against A")
    public void deductFromRetired() throws Exception {
        var event = originalEvents.values().stream()
                .filter(e -> e.path("originalStockId").asString().equals(ids.get("A"))).findFirst().orElseThrow();
        String ingredient = event.path("after").path("ingredientId").asString();
        conflict = json.readTree(server.sendAs("alice", "POST", "/stock/" + ids.get("A") + "/deductions", """
                {"operation":"CONSUME","quantity":"1","unit":"g","reviewedKey":{
                  "ingredientId":"%s","unit":"g","location":"FREEZER","expiryDate":"2026-11-30"}}
                """.formatted(ingredient), 409));
    }

    @Then("the response is ENTRY_MERGED with C as the resolved stock ID")
    public void redirect() {
        assertThat(conflict.path("code").asString()).isEqualTo("ENTRY_MERGED");
        assertThat(conflict.path("resolvedStockId").asString()).isEqualTo(ids.get("C"));
    }

    @Then("no deduction event is recorded")
    public void noDeduction() throws Exception {
        assertThat(get("alice", "/history").path("items").size()).isEqualTo(7);
    }

    @When("Bob opens history for A")
    public void foreignHistory() throws Exception {
        forbidden = json.readTree(server.sendAs("bob", "GET", "/stock/" + ids.get("A") + "/history", null, 404));
    }

    @Then("the response is identical to opening history for an unknown entry")
    public void sameAsUnknown() throws Exception {
        var unknown = json.readTree(server.sendAs("bob", "GET", "/stock/" + UUID.randomUUID() + "/history", null, 404));
        assertThat(forbidden.path("code")).isEqualTo(unknown.path("code"));
        assertThat(forbidden.path("detail")).isEqualTo(unknown.path("detail"));
    }

    @Then("no stock or event details are returned")
    public void privateDetails() {
        assertThat(forbidden.has("items")).isFalse();
        assertThat(forbidden.has("resolvedStockId")).isFalse();
    }

    @Then("C still has 1000.000 g")
    public void balanceUnchanged() throws Exception {
        balance();
    }

    private void add(String label, String name, String quantity) throws Exception {
        var result = json.readTree(server.sendAs("alice", "POST", "/stock/additions", """
                {"ingredientName":"%s","quantity":"%s","unit":"g","location":"FREEZER","expiryDate":"2026-11-30"}
                """.formatted(name, quantity), 201));
        ids.put(label, result.path("stock").path("id").asString());
    }

    private void correct(String label, String name, int revision) throws Exception {
        String ingredient = get("alice", "/ingredients/resolve?name=" + name)
                .path("candidates").get(0).path("id").asString();
        server.sendAs("alice", "PATCH", "/stock/" + ids.get(label), """
                {"expectedRevision":%d,"ingredientId":"%s"}
                """.formatted(revision, ingredient), 200);
    }

    private JsonNode get(String token, String path) throws Exception {
        return json.readTree(server.sendAs(token, "GET", path, null, 200));
    }

    private void assertMerge(JsonNode event, String source, String target) {
        var merge = event.path("merge");
        assertThat(merge.path("sourceId").asString()).isEqualTo(ids.get(source));
        assertThat(merge.path("targetId").asString()).isEqualTo(ids.get(target));
        assertThat(merge.path("resultId").asString()).isEqualTo(ids.get(target));
    }
}
