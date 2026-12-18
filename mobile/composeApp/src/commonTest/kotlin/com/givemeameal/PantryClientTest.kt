@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
package com.givemeameal

import com.givemeameal.network.*
import com.givemeameal.pantry.StockViewModel
import com.givemeameal.proposals.ProposalViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.Json
import kotlin.test.*

class PantryClientTest {
    @Test fun sessionRejectsInsecureEndpointsAndMalformedTokens() {
        for (url in listOf("http://example.com", "https://user:password@example.com", "https://example.com?query=1", "https://example.com#fragment")) {
            assertFailsWith<IllegalArgumentException> { PantrySession(url, "token") }
        }
        assertFailsWith<IllegalArgumentException> { PantrySession("https://example.com", "token with spaces") }
        assertFailsWith<IllegalArgumentException> { PantrySession("http://localhost", "token", true) }
        PantrySession("http://10.0.2.2:8080", "token", true)
        assertEquals("SessionCredentials([redacted])", SessionCredentials("https://example.com", "secret").toString())
    }

    @Test fun clientPreservesExactStringsAuthenticationAndCommandKey() = runTest {
        val engine = MockEngine { request ->
            assertEquals("Bearer test-token", request.headers[HttpHeaders.Authorization])
            assertEquals("retry-key", request.headers["Idempotency-Key"])
            assertTrue(request.body.toByteArray().decodeToString().contains("\"quantity\":\"0.001\""))
            respond("""{"stock":{"id":"s","ingredientId":"i","ingredientName":"Chicken","quantity":"0.001","unit":"g","expired":false,"revision":1},"eventIds":["e"]}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val http = HttpClient(engine) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        try {
            val client = PantryApiClient(http, PantrySession("https://example.com", "test-token"))
            assertEquals("0.001", client.addStock(AddStock("i", "0.001", "g"), "retry-key").stock.quantity)
        } finally { http.close() }
    }

    @Test fun proposalRetryKeepsIdentityAndPreservesEditsOnStaleConflict() = runTest {
        val model = ProposalViewModel(this)
        model.load(ProposalDraft("p", "PENDING", 1, listOf(ProposalItem("i", quantity = "1"))))
        val edited = model.updates.single().copy(quantity = "2")
        model.updates = listOf(edited)
        val keys = mutableListOf<String>()
        model.run("confirm") { keys += it; throw IllegalStateException("network failure") }
        advanceUntilIdle()
        model.run("confirm") { keys += it; throw PantryApiException(503, PantryProblem(code="WRITE_BUSY")) }
        advanceUntilIdle()
        model.run("confirm") { keys += it; throw PantryApiException(409, PantryProblem(code="STALE_REVISION")) }
        advanceUntilIdle()
        assertEquals(1, keys.distinct().size)
        assertEquals(edited, model.updates.single())
        assertTrue(model.refreshRequired)
        model.run("confirm") { keys += it }
        advanceUntilIdle()
        assertNotEquals(keys[2], keys[3])
    }

    @Test fun expiredProposalAndDuplicateSubmissionHaveExplicitStates() = runTest {
        val model=ProposalViewModel(this)
        var calls=0
        model.run("confirm") { calls++; throw PantryApiException(410,PantryProblem(code="PROPOSAL_EXPIRED")) }
        model.run("confirm") { calls++ }
        advanceUntilIdle()
        assertEquals(1,calls)
        assertTrue(model.expired)
        assertFalse(model.busy)
    }

    @Test fun stockNetworkFailureLeavesTheEntryFormAvailable() = runTest {
        val engine=MockEngine(MockEngineConfig().apply {
            dispatcher=StandardTestDispatcher(testScheduler)
            addHandler { throw IllegalStateException("offline") }
        })
        val http=HttpClient(engine)
        try {
            val model=StockViewModel(PantryApiClient(http,PantrySession("https://example.com","token")),this)
            model.nameChanged("chicken");model.quantity="0.001";model.unit="g"
            model.resolve();advanceUntilIdle()
            assertEquals("chicken",model.name)
            assertEquals("0.001",model.quantity)
            assertNotNull(model.error)
            assertFalse(model.busy)
        } finally { http.close() }
    }
}
