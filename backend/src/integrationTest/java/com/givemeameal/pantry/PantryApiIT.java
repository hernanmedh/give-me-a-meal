package com.givemeameal.pantry;

import com.givemeameal.support.PostgresPantrySupport;
import com.givemeameal.support.PostgresPantrySupport.Response;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import tools.jackson.databind.JsonNode;
import static org.assertj.core.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PantryApiIT {
    final PostgresPantrySupport server = new PostgresPantrySupport();
    @BeforeAll void start() throws Exception { server.start(); }
    @AfterAll void stop() { server.close(); }
    String owner() { return UUID.randomUUID().toString(); }
    String id(JsonNode node) { return node.path("id").asString(); }
    JsonNode get(String owner, String route) { return server.ok(owner,"GET",route,null,200); }

    @Test void signedTokensRequireIssuerAudienceSignatureAndTimes() {
        String user = owner();
        get(user,"/stock");
        server.request(null,"GET","/stock",null).expect(401);
        Instant now = Instant.now();
        for (String token : List.of("invalid",
                PostgresPantrySupport.token(user,"https://wrong.example","pantry",now.minusSeconds(10),now.plusSeconds(300),PostgresPantrySupport.KEY),
                PostgresPantrySupport.token(user,PostgresPantrySupport.ISSUER,"wrong",now.minusSeconds(10),now.plusSeconds(300),PostgresPantrySupport.KEY),
                PostgresPantrySupport.token(user,PostgresPantrySupport.ISSUER,"pantry",now.minusSeconds(600),now.minusSeconds(120),PostgresPantrySupport.KEY),
                PostgresPantrySupport.token(user,PostgresPantrySupport.ISSUER,"pantry",now.plusSeconds(300),now.plusSeconds(600),PostgresPantrySupport.KEY),
                PostgresPantrySupport.token(user,PostgresPantrySupport.ISSUER,"pantry",now.minusSeconds(10),now.plusSeconds(300),PostgresPantrySupport.key()))) {
            var response = server.requestToken(token,"GET","/stock",null,UUID.randomUUID()).expect(401);
            assertThat(response.json().path("code").asString()).isEqualTo("AUTHENTICATION_REQUIRED");
        }
    }

    @Test void malformedRequestsReturnSanitizedProblems() {
        String user=owner();
        assertThat(server.request(user,"POST","/stock/additions","{broken private instruction").expect(400).body())
                .contains("INVALID_REQUEST").doesNotContain("private instruction","Exception");
        assertThat(server.request(user,"GET","/stock/not-a-uuid",null).expect(400).json().path("code").asString())
                .isEqualTo("INVALID_REQUEST");
    }

    @Test void exactUnitsResolutionLocationsLimitsPaginationAndReplay() {
        String user = owner();
        assertThat(get(user,"/ingredients/resolve?name=scallion").path("candidates").get(0).path("name").asString()).isEqualTo("Spring onion");
        assertThat(get(user,"/ingredients/resolve?name=peppers").path("status").asString()).isEqualTo("AMBIGUOUS");
        var ingredient = server.ok(user,"POST","/ingredients",Map.of("name","my herb"),201);
        assertThat(get(owner(),"/ingredients/resolve?name=my%20herb").path("status").asString()).isEqualTo("UNKNOWN");
        server.request(user,"POST","/ingredients",Map.of("name","my herb")).expect(409);
        UUID key = UUID.randomUUID();
        var body = Map.of("ingredientId",id(ingredient),"quantity","0.100","unit","count");
        var first = server.request(user,"POST","/stock/additions",body,key).expect(201);
        assertThat(server.request(user,"POST","/stock/additions",body,key).expect(201).body()).isEqualTo(first.body());
        assertThat(server.request(user,"POST","/stock/additions",Map.of("ingredientId",id(ingredient),"quantity","1","unit","count"),key)
                .expect(409).json().path("code").asString()).isEqualTo("IDEMPOTENCY_CONFLICT");
        for (String unit : List.of("count","g","kg","mL","L")) {
            server.add(user,"chicken","0.100",unit);
            var stock = server.add(user,"chicken","0.200",unit);
            assertThat(stock.path("quantity").asString()).isEqualTo("0.300");
            server.request(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","0.0001","unit",unit)).expect(422);
        }
        for (String location : List.of("PANTRY","REFRIGERATOR","FREEZER")) {
            var stock = server.ok(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","1","unit","g",
                    "location",location,"expiryDate","2026-11-01"),201).path("stock");
            assertThat(stock.path("expired").asBoolean()).isTrue();
            assertThat(get(user,"/stock?location="+location).path("items").size()).isEqualTo(1);
        }
        assertThat(get(user,"/stock?location=UNSPECIFIED").path("items").size()).isEqualTo(6);
        var page = get(user,"/stock?limit=1");
        assertThat(page.path("items").size()).isEqualTo(1);
        assertThat(get(user,"/stock?limit=1&cursor="+page.path("nextCursor").asString()).path("items").get(0)).isNotEqualTo(page.path("items").get(0));
        server.request(owner(),"GET","/stock?cursor="+page.path("nextCursor").asString(),null).expect(400);
        server.add(user,"turkey","999999999999.999","g");
        long events = server.count("pantry_inventory_event",user);
        server.request(user,"POST","/stock/additions",Map.of("ingredientName","turkey","quantity","0.001","unit","g")).expect(422);
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(events);
        for (Object quantity : List.of("-1","0","1e2",1.5)) server.request(user,"POST","/stock/additions",
                Map.of("ingredientName","chicken","quantity",quantity,"unit","g")).expect(422);
    }

    @Test void ownerIsolationForStockPrivateIngredientsHistoryAndProposals() {
        String alice=owner(), bob=owner();
        var stock=server.add(alice,"chicken","1","g");
        var proposal=server.ok(alice,"POST","/proposals",Map.of("instruction","missing"),201);
        var ingredient=server.ok(alice,"POST","/ingredients",Map.of("name","secret herb"),201);
        for (String path : List.of("/stock/"+id(stock),"/stock/"+id(stock)+"/history","/proposals/"+id(proposal))) {
            var foreign=server.request(bob,"GET",path,null).expect(404);
            var unknown=server.request(bob,"GET",path.replace(id(stock),UUID.randomUUID().toString()).replace(id(proposal),UUID.randomUUID().toString()),null).expect(404);
            for (String field : List.of("code", "title", "detail", "status")) {
                assertThat(foreign.json().path(field)).isEqualTo(unknown.json().path(field));
            }
        }
        server.request(bob,"POST","/stock/"+id(stock)+"/deductions",server.deduction(stock,"1","CONSUME")).expect(404);
        server.request(bob,"POST","/stock/additions",Map.of("ingredientId",id(ingredient),"quantity","1","unit","g")).expect(404);
        for (String action : List.of("confirmation","cancellation")) server.request(bob,"POST","/proposals/"+id(proposal)+"/"+action,Map.of("expectedRevision",1)).expect(404);
        server.request(bob,"PUT","/proposals/"+id(proposal)+"/items",Map.of("expectedRevision",1,"items",List.of())).expect(404);
        assertThat(get(alice,"/stock/"+id(stock)).path("quantity").asString()).isEqualTo("1.000");
    }

    @Test void overlappingAdditionsPreserveBothExistingAndAbsentKeysAndDuplicateCommands() throws Exception {
        for (boolean existing : List.of(false,true)) {
            String user=owner(); if(existing) server.add(user,"chicken","500","g");
            var pantry=server.pantry(user);
            var results=server.overlap(pantry,
                    ()->server.request(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","100","unit","g")),
                    ()->server.request(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","200","unit","g")));
            assertThat(results).allSatisfy(r->assertThat(r.status()).isIn(200,201));
            assertThat(get(user,"/stock").path("items").get(0).path("quantity").asString()).isEqualTo(existing?"800.000":"300.000");
            assertThat(server.count("pantry_inventory_event",user)).isEqualTo(existing?3:2);
        }
        String user=owner(); UUID command=UUID.randomUUID();
        var body=Map.of("ingredientName","chicken","quantity","1","unit","g");
        var results=server.overlap(server.pantry(user),()->server.request(user,"POST","/stock/additions",body,command),
                ()->server.request(user,"POST","/stock/additions",body,command));
        assertThat(results.get(0).expect(201).body()).isEqualTo(results.get(1).expect(201).body());
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(1);
    }

    @Test void competingDeductionsCannotOverdrawAndStaleAbsoluteChangesCannotOverwrite() throws Exception {
        String user=owner(); var stock=server.add(user,"chicken","500","g"); String route="/stock/"+id(stock);
        var results=server.overlap(server.pantry(user),
                ()->server.request(user,"POST",route+"/deductions",server.deduction(stock,"300","CONSUME")),
                ()->server.request(user,"POST",route+"/deductions",server.deduction(stock,"300","DISCARD")));
        assertThat(results.stream().map(Response::status)).containsExactlyInAnyOrder(200,409);
        assertThat(get(user,route).path("quantity").asString()).isEqualTo("200.000");
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(2);
        server.request(user,"PUT",route+"/quantity",Map.of("expectedRevision",1,"quantity","100","unit","g")).expect(409);
        server.request(user,"PATCH",route,Map.of("expectedRevision",1,"location","FREEZER")).expect(409);
        var current=get(user,route);
        server.ok(user,"PUT",route+"/quantity",Map.of("expectedRevision",current.path("revision").asLong(),"quantity","0","unit","g"),200);
        assertThat(get(user,"/stock").path("items").size()).isZero();
        assertThat(get(user,route+"/history").path("items").size()).isEqualTo(3);
        assertThat(server.add(user,"chicken","1","g").path("id")).isEqualTo(stock.path("id"));
    }

    @Test void correctionMergeHistoryWatermarksAndUnitReplacementRules() {
        String user=owner(); var a=server.add(user,"chicken","200","g"); var b=server.add(user,"turkey","500","g");
        var c=server.add(user,"duck","300","g");
        String before=get(user,"/stock/"+id(b)+"/history?limit=1").path("nextCursor").asString();
        server.ok(user,"PATCH","/stock/"+id(a),Map.of("expectedRevision",1,"ingredientId",b.path("ingredientId").asString()),200);
        var page=get(user,"/stock/"+id(a)+"/history?limit=1");
        server.ok(user,"PATCH","/stock/"+id(b),Map.of("expectedRevision",2,"ingredientId",c.path("ingredientId").asString()),200);
        server.request(user,"GET","/stock/"+id(a)+"/history?limit=1&cursor="+page.path("nextCursor").asString(),null).expect(409);
        for(var original:List.of(a,b,c)) {
            var history=get(user,"/stock/"+id(original)+"/history");
            assertThat(history.path("resolvedStockId").asString()).isEqualTo(id(c));
            assertThat(history.path("items").size()).isEqualTo(7);
        }
        server.request(user,"POST","/stock/"+id(a)+"/deductions",server.deduction(a,"1","CONSUME")).expect(409);
        assertThat(get(user,"/stock/"+id(c)).path("quantity").asString()).isEqualTo("1000.000");
        server.request(user,"PATCH","/stock/"+id(c),Map.of("expectedRevision",2,"unit","kg")).expect(422);
        var changed=server.ok(user,"PATCH","/stock/"+id(c),Map.of("expectedRevision",2,"unit","kg","quantity","1"),200).path("stock");
        var wrongUnit=(Map<String,Object>)server.deduction(changed,"0.5","CONSUME");
        var request=new HashMap<>(wrongUnit);request.put("unit","g");
        server.request(user,"POST","/stock/"+id(c)+"/deductions",request).expect(422);
        var history=get(user,"/history?limit=1");
        server.add(user,"avocado","1","count");
        var continuation=get(user,"/history?limit=1&cursor="+history.path("nextCursor").asString());
        assertThat(continuation.path("items").get(0).path("ingredientName").asString()).isNotEqualTo("Avocado");
    }

    @Test void correctionsCompetingWithAdditionsAndDeductionsRespectSerialOutcomes() throws Exception {
        for (boolean reverse : List.of(false,true)) {
            String user=owner();var chicken=server.add(user,"chicken","200","g");var turkey=server.add(user,"turkey","500","g");
            var correction=(java.util.function.Supplier<Response>)()->server.request(user,"PATCH","/stock/"+id(chicken),
                    Map.of("expectedRevision",1,"ingredientId",turkey.path("ingredientId").asString()));
            var addition=(java.util.function.Supplier<Response>)()->server.request(user,"POST","/stock/additions",
                    Map.of("ingredientName","chicken","quantity","100","unit","g"));
            var results=server.overlap(server.pantry(user),reverse?addition:correction,reverse?correction:addition);
            assertThat(results.stream().filter(r->r.status()>=200&&r.status()<300).count()).isGreaterThanOrEqualTo(1);
            var entries=get(user,"/stock").path("items");
            java.math.BigDecimal sum=java.math.BigDecimal.ZERO;
            for(var entry:entries)sum=sum.add(new java.math.BigDecimal(entry.path("quantity").asString()));
            assertThat(sum).isEqualByComparingTo("800");
            assertThat(server.count("pantry_inventory_event",user)).isIn(3L,5L);

            String other=owner();var target=server.add(other,"chicken","500","g");String route="/stock/"+id(target);
            var relocate=(java.util.function.Supplier<Response>)()->server.request(other,"PATCH",route,Map.of("expectedRevision",1,"location","FREEZER"));
            var deduction=(java.util.function.Supplier<Response>)()->server.request(other,"POST",route+"/deductions",server.deduction(target,"100","CONSUME"));
            var race=server.overlap(server.pantry(other),reverse?deduction:relocate,reverse?relocate:deduction);
            assertThat(race.stream().map(Response::status)).containsExactlyInAnyOrder(200,409);
            assertThat(get(other,route).path("quantity").asString()).isIn("400.000","500.000");
            assertThat(server.count("pantry_inventory_event",other)).isEqualTo(2);
        }
    }

    @Test void competingMergesPreserveIdentitiesTotalBalanceAndAcyclicLineage() throws Exception {
        for(boolean reverse:List.of(false,true)){
            String user=owner();var a=server.add(user,"chicken","200","g");var b=server.add(user,"turkey","500","g");var c=server.add(user,"duck","300","g");
            var first=(java.util.function.Supplier<Response>)()->server.request(user,"PATCH","/stock/"+id(a),Map.of("expectedRevision",1,"ingredientId",b.path("ingredientId").asString()));
            var second=(java.util.function.Supplier<Response>)()->server.request(user,"PATCH","/stock/"+id(b),Map.of("expectedRevision",1,"ingredientId",c.path("ingredientId").asString()));
            var results=server.overlap(server.pantry(user),reverse?second:first,reverse?first:second);
            assertThat(results).allSatisfy(r->assertThat(r.status()).isIn(200,409));
            java.math.BigDecimal total=java.math.BigDecimal.ZERO;
            for(var entry:get(user,"/stock").path("items"))total=total.add(new java.math.BigDecimal(entry.path("quantity").asString()));
            assertThat(total).isEqualByComparingTo("1000");
            for(var original:List.of(a,b,c)){
                var history=get(user,"/stock/"+id(original)+"/history");
                var eventIds=new HashSet<String>();history.path("items").forEach(e->assertThat(eventIds.add(e.path("eventId").asString())).isTrue());
            }
        }
    }
}
