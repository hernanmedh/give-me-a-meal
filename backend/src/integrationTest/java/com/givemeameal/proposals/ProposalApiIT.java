package com.givemeameal.proposals;

import com.givemeameal.support.PostgresPantrySupport;
import com.givemeameal.support.PostgresPantrySupport.Response;
import com.givemeameal.proposals.application.*;
import com.givemeameal.pantry.application.PantryCommandStore;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import tools.jackson.databind.JsonNode;
import static org.assertj.core.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProposalApiIT {
    final PostgresPantrySupport server=new PostgresPantrySupport();
    @BeforeAll void start() throws Exception { server.start(); }
    @AfterAll void stop() { server.close(); }
    String owner() { return UUID.randomUUID().toString(); }
    String route(JsonNode draft) { return "/proposals/"+draft.path("id").asString(); }
    JsonNode create(String user,String instruction) { return server.ok(user,"POST","/proposals",Map.of("instruction",instruction),201); }
    void cleanup() { new ProposalRetention(server.app.getBean(ProposalRetention.Store.class),server.app.getBean(ProposalStore.class),
            server.app.getBean(PantryCommandStore.class),server.clock).runBatch(); }

    @Test void reviewEditConfirmReplayAndCancelledState() {
        String user=owner(); var draft=create(user,"missing");
        assertThat(draft.path("items").get(0).path("issues").toString()).contains("QUANTITY_REQUIRED","UNIT_REQUIRED");
        server.request(user,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1)).expect(422);
        var item=PostgresPantrySupport.JSON.convertValue(draft.path("items").get(0),Map.class);
        var edit=new HashMap<String,Object>(item);
        edit.remove("issues");edit.remove("selection");edit.put("quantity","0.125");edit.put("unit","kg");
        var edited=server.ok(user,"PUT",route(draft)+"/items",Map.of("expectedRevision",1,"items",List.of(edit)),200);
        assertThat(edited.path("revision").asInt()).isEqualTo(2);
        server.request(user,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1)).expect(409);
        UUID key=UUID.randomUUID(); var body=Map.of("expectedRevision",2);
        var result=server.request(user,"POST",route(draft)+"/confirmation",body,key).expect(200);
        assertThat(server.request(user,"POST",route(draft)+"/confirmation",body,key).expect(200).body()).isEqualTo(result.body());
        assertThat(server.request(user,"POST",route(draft)+"/confirmation",body).expect(200).body()).isEqualTo(result.body());
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(1);
        server.request(user,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1),key).expect(409);
        server.request(user,"PUT",route(draft)+"/items",Map.of("expectedRevision",2,"items",List.of(edit))).expect(409);
        var cancel=create(user,"missing");
        server.ok(user,"POST",route(cancel)+"/cancellation",Map.of("expectedRevision",1),200);
        server.request(user,"POST",route(cancel)+"/confirmation",Map.of("expectedRevision",2)).expect(409);
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(1);
    }

    @Test void rejectedLaterItemRollsBackStockEventsStateAndReceiptAfterWrites() {
        String user=owner();server.add(user,"chicken","1","g");
        var draft=create(user,"I bought two avocados and discarded 2 g of chicken");
        long receipts=server.count("pantry_command_receipt",user);
        var result=server.request(user,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1)).expect(409);
        assertThat(result.json().path("itemId").asString()).isEqualTo(draft.path("items").get(1).path("id").asString());
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(1);
        assertThat(server.count("pantry_stock",user)).isEqualTo(1);
        assertThat(server.count("pantry_command_receipt",user)).isEqualTo(receipts);
        assertThat(server.ok(user,"GET",route(draft),null,200).path("state").asString()).isEqualTo("PENDING");
    }

    @Test void competingBatchesAreAtomicAndSameProposalCannotApplyTwice() throws Exception {
        String user=owner();server.add(user,"chicken","500","g");
        var a=create(user,"consume 300 avocados");var b=create(user,"discard 300 apples");
        final var second=b;
        var results=server.overlap(server.pantry(user),
                ()->server.request(user,"POST",route(a)+"/confirmation",Map.of("expectedRevision",1)),
                ()->server.request(user,"POST",route(second)+"/confirmation",Map.of("expectedRevision",1)));
        assertThat(results.stream().map(Response::status)).containsExactlyInAnyOrder(200,409);
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(3);
        var stock=server.ok(user,"GET","/stock",null,200).path("items");
        assertThat(stock.size()).isEqualTo(2);
        stock.forEach(item->{ if(item.path("ingredientName").asString().equals("Chicken")) assertThat(item.path("quantity").asString()).isEqualTo("200.000"); });
        String next=owner();var draft=create(next,"sample");
        var duplicate=server.overlap(server.pantry(next),()->server.request(next,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1)),
                ()->server.request(next,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1)));
        assertThat(duplicate.get(0).expect(200).body()).isEqualTo(duplicate.get(1).expect(200).body());
        assertThat(server.count("pantry_inventory_event",next)).isEqualTo(2);
    }

    @Test void changedTargetAndAmbiguityRequireReviewAndProviderFaultsAreSanitized() {
        String user=owner();var stock=server.add(user,"chicken","500","g");var draft=create(user,"consume 100 avocados");
        server.ok(user,"PATCH","/stock/"+stock.path("id").asString(),Map.of("expectedRevision",1,"location","FREEZER"),200);
        assertThat(server.request(user,"POST",route(draft)+"/confirmation",Map.of("expectedRevision",1)).expect(409)
                .json().path("code").asString()).isEqualTo("TARGET_CHANGED");
        var ambiguous=create(user,"ambiguous");
        assertThat(ambiguous.path("items").get(0).path("issues").toString()).contains("INGREDIENT_AMBIGUOUS");
        var unavailable=server.request(user,"POST","/proposals",Map.of("instruction","unavailable")).expect(503);
        assertThat(unavailable.body()).doesNotContain("secret","diagnostic");
        server.request(user,"POST","/proposals",Map.of("instruction","unsupported")).expect(422);
    }

    @Test void expiryRenewalCleanupAndCancelledTombstonesPreventNewDrafts() {
        String user=owner();UUID createKey=UUID.randomUUID();var request=Map.of("instruction","missing");
        var initial=server.request(user,"POST","/proposals",request,createKey).expect(201).json();
        Instant created=server.clock.now;
        server.clock.now=created.plus(Duration.ofDays(29));
        var edits=List.of(Map.of("id",initial.path("items").get(0).path("id").asString(),"operation","ADD","ingredientName","chicken","quantity","1","unit","g"));
        UUID editKey=UUID.randomUUID();var editBody=Map.of("expectedRevision",1,"items",edits);
        server.request(user,"PUT",route(initial)+"/items",editBody,editKey).expect(200);
        server.clock.now=created.plus(Duration.ofDays(30));
        server.ok(user,"GET",route(initial),null,200);
        server.clock.now=created.plus(Duration.ofDays(59));
        server.request(user,"GET",route(initial),null).expect(410);
        for(String action:List.of("confirmation","cancellation"))server.request(user,"POST",route(initial)+"/"+action,Map.of("expectedRevision",2)).expect(410);
        server.request(user,"PUT",route(initial)+"/items",Map.of("expectedRevision",2,"items",edits)).expect(410);
        server.request(user,"POST","/proposals",request,createKey).expect(410);
        cleanup();
        assertThat(server.count("pantry_proposal_item",user)).isZero();
        server.request(user,"POST","/proposals",request,createKey).expect(410);
        server.request(user,"PUT",route(initial)+"/items",editBody,editKey).expect(410);
        assertThat(server.count("pantry_proposal",user)).isEqualTo(1);
        String cancelledUser=owner();UUID cancelledKey=UUID.randomUUID();
        var cancelled=server.request(cancelledUser,"POST","/proposals",request,cancelledKey).expect(201).json();
        UUID cancelKey=UUID.randomUUID();var cancelBody=Map.of("expectedRevision",1);
        server.request(cancelledUser,"POST",route(cancelled)+"/cancellation",cancelBody,cancelKey).expect(200);
        server.clock.now=server.clock.now.plus(Duration.ofDays(30));cleanup();
        assertThat(server.count("pantry_proposal_item",cancelledUser)).isZero();
        server.request(cancelledUser,"POST","/proposals",request,cancelledKey).expect(409);
        server.request(cancelledUser,"POST",route(cancelled)+"/cancellation",cancelBody,cancelKey).expect(200);
    }
}
