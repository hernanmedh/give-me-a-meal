package com.givemeameal.acceptance;

import com.givemeameal.support.PostgresPantrySupport;
import com.givemeameal.support.PostgresPantrySupport.Response;
import io.cucumber.java.After;
import io.cucumber.java.en.*;
import java.util.*;
import tools.jackson.databind.JsonNode;
import static org.assertj.core.api.Assertions.*;

public class PantryIntegritySteps {
    final PostgresPantrySupport server=new PostgresPantrySupport();
    final String user="alice";
    JsonNode stock,draft,refrigerator;
    String unit;
    List<Response> results;
    String proposalRoute(){return "/proposals/"+draft.path("id").asString();}
    String stockRoute(){return "/stock/"+stock.path("id").asString();}
    JsonNode get(String route){return server.ok(user,"GET",route,null,200);}
    @Given("a pantry integrity test session") public void start() throws Exception {server.start();}
    @After("@integrity") public void stop(){server.close();}
    @When("I add 0.100 and 0.200 in {string}") public void decimals(String unit){
        this.unit=unit;server.add(user,"chicken","0.100",unit);stock=server.add(user,"chicken","0.200",unit);
    }
    @Then("the balance is exactly 0.300 and overprecision cannot change it") public void exact(){
        assertThat(stock.path("quantity").asString()).isEqualTo("0.300");
        server.request(user,"POST",stockRoute()+"/deductions",server.deduction(stock,"0.0001","CONSUME")).expect(422);
        assertThat(get(stockRoute()).path("quantity").asString()).isEqualTo("0.300");
        assertThat(get("/history").path("items").size()).isEqualTo(2);
    }
    @When("I submit overlapping additions of 100 g and 200 g") public void concurrentAdd() throws Exception {
        results=server.overlap(server.pantry(user),
                ()->server.request(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","100","unit","g")),
                ()->server.request(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","200","unit","g")));
    }
    @Then("the balance is 300 g with two addition events") public void added(){
        assertThat(results.stream().map(Response::status)).containsExactlyInAnyOrder(200,201);
        assertThat(get("/stock").path("items").get(0).path("quantity").asString()).isEqualTo("300.000");
        assertThat(get("/history").path("items").size()).isEqualTo(2);
    }
    @When("I submit overlapping deductions of 300 g against 500 g") public void concurrentDeduct() throws Exception {
        stock=server.add(user,"chicken","500","g");
        results=server.overlap(server.pantry(user),
                ()->server.request(user,"POST",stockRoute()+"/deductions",server.deduction(stock,"300","CONSUME")),
                ()->server.request(user,"POST",stockRoute()+"/deductions",server.deduction(stock,"300","DISCARD")));
    }
    @Then("exactly one deduction succeeds and 200 g remains") public void deducted(){
        assertThat(results.stream().map(Response::status)).containsExactlyInAnyOrder(200,409);
        assertThat(get(stockRoute()).path("quantity").asString()).isEqualTo("200.000");
        assertThat(get("/history").path("items").size()).isEqualTo(2);
    }
    @When("I confirm overlapping batches that each deduct 300 g from 500 g and add different fruit") public void batches() throws Exception {
        stock=server.add(user,"chicken","500","g");
        var a=server.ok(user,"POST","/proposals",Map.of("instruction","consume 300 avocados"),201);
        var b=server.ok(user,"POST","/proposals",Map.of("instruction","discard 300 apples"),201);
        results=server.overlap(server.pantry(user),
                ()->server.request(user,"POST","/proposals/"+a.path("id").asString()+"/confirmation",Map.of("expectedRevision",1)),
                ()->server.request(user,"POST","/proposals/"+b.path("id").asString()+"/confirmation",Map.of("expectedRevision",1)));
    }
    @Then("only the successful batch changes stock and history") public void atomic(){
        assertThat(results.stream().map(Response::status)).containsExactlyInAnyOrder(200,409);
        assertThat(get(stockRoute()).path("quantity").asString()).isEqualTo("200.000");
        assertThat(get("/stock").path("items").size()).isEqualTo(2);
        assertThat(get("/history").path("items").size()).isEqualTo(3);
    }
    @When("I propose consuming chicken that exists in the freezer and refrigerator") public void ambiguous(){
        for(String location:List.of("FREEZER","REFRIGERATOR")) {
            stock=server.ok(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","500","unit","g","location",location),201).path("stock");
            if(location.equals("REFRIGERATOR"))refrigerator=stock;
        }
        draft=server.ok(user,"POST","/proposals",Map.of("instruction","consume 100 avocados"),201);
    }
    @Then("confirmation requires a selected stock entry") public void selectionRequired(){
        assertThat(draft.path("items").get(0).path("issues").toString()).contains("TARGET_REQUIRED");
        server.request(user,"POST",proposalRoute()+"/confirmation",Map.of("expectedRevision",1)).expect(422);
    }
    @When("I select the refrigerator entry and save the review") public void select(){
        var items=new ArrayList<Map<String,Object>>();
        for(var item:draft.path("items")){
            Map<String,Object> edited=new HashMap<>(PostgresPantrySupport.JSON.convertValue(item,Map.class));
            edited.remove("issues");edited.remove("selection");
            if(item.path("operation").asString().equals("CONSUME"))edited.put("stockId",refrigerator.path("id").asString());
            items.add(edited);
        }
        draft=server.ok(user,"PUT",proposalRoute()+"/items",Map.of("expectedRevision",1,"items",items),200);
    }
    @Then("confirmation deducts only from the refrigerator") public void selected(){
        server.ok(user,"POST",proposalRoute()+"/confirmation",Map.of("expectedRevision",2),200);
        get("/stock").path("items").forEach(item->{
            if(item.path("ingredientName").asString().equals("Chicken")) assertThat(item.path("quantity").asString())
                    .isEqualTo(item.path("location").asString().equals("REFRIGERATOR")?"400.000":"500.000");
        });
    }
    @When("I describe chicken without a quantity or unit") public void missing(){draft=server.ok(user,"POST","/proposals",Map.of("instruction","missing"),201);}
    @Then("inventory and history stay empty during review") public void unchanged(){
        assertThat(get("/stock").path("items").size()).isZero();assertThat(get("/history").path("items").size()).isZero();
    }
    @When("I supply 0.500 kg and save the review") public void edit(){
        var item=Map.of("id",draft.path("items").get(0).path("id").asString(),"operation","ADD","ingredientName","chicken","quantity","0.500","unit","kg");
        draft=server.ok(user,"PUT",proposalRoute()+"/items",Map.of("expectedRevision",1,"items",List.of(item)),200);
    }
    @Then("confirming applies exactly the edited amount") public void edited(){
        server.ok(user,"POST",proposalRoute()+"/confirmation",Map.of("expectedRevision",2),200);
        assertThat(get("/stock").path("items").get(0).path("quantity").asString()).isEqualTo("0.500");
    }
    @When("I add private stock and another user requests it") public void foreign(){stock=server.add(user,"chicken","1","g");}
    @Then("the other user receives not found and an anonymous user is denied") public void denied(){
        server.request("bob","GET",stockRoute(),null).expect(404);server.request(null,"GET",stockRoute(),null).expect(401);
    }
}
