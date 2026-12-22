package com.givemeameal.recipes

import com.givemeameal.network.CookingRequest
import com.givemeameal.network.CookingResult
import com.givemeameal.network.CookingTotal
import com.givemeameal.network.PantryApiException
import com.givemeameal.network.PantryProblem
import com.givemeameal.network.RecipeAvailability
import com.givemeameal.network.RecipeDetail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CookingViewModelTest {
    @Test
    fun shortageCanBeCancelledOrConfirmedWithTheDesignatedKey() = runTest {
        val store = MemoryStore()
        val sent = mutableListOf<Pair<String, CookingRequest>>()
        val model = CookingViewModel("endpoint", store, { "pantry" }) { id, key, request ->
            assertEquals(key, store.load("endpoint", "pantry")?.key)
            sent += key to request
            if (request.confirmationOf == null) CookingResult("CONFIRMATION_REQUIRED", key, id, "version",
                "confirm-key", listOf(CookingTotal("chicken", "g", "300.000", "200.000")))
            else CookingResult("APPLIED", key, id, "version", totals =
                listOf(CookingTotal("chicken", "g", "300.000", "200.000")))
        }
        model.reconnect()
        assertTrue(model.canCook(detail, comparison))
        assertFalse(model.canCook(detail, comparison.copy(recipeVersion = "outdated")))
        assertFalse(model.canCook(detail, comparison.copy(pantryScope = "other")))
        assertFalse(model.madeIt(detail, comparison))
        assertEquals("200.000", model.preview?.totals?.single()?.missing)
        model.cancelPreview()
        assertNull(model.preview)
        assertEquals(1, sent.size)
        model.madeIt(detail, comparison)
        assertTrue(model.confirm())
        assertEquals("confirm-key", sent.last().first)
        assertEquals(sent[1].first, sent.last().second.confirmationOf)
        assertNull(store.load("endpoint", "pantry"))
    }

    @Test
    fun unknownOutcomeResumesOnlyUnderItsOriginalPantryWithTheSameRequest() = runTest {
        val store = MemoryStore()
        var signedIn = "pantry"
        val sent = mutableListOf<Pair<String, CookingRequest>>()
        fun model() = CookingViewModel("endpoint", store, { signedIn }) { id, key, request ->
            sent += key to request
            if (sent.size == 1) error("response lost")
            CookingResult("APPLIED", key, id, "version")
        }
        val original = model()
        original.reconnect()
        assertFalse(original.madeIt(detail, comparison))
        assertFalse(original.canCook(detail, comparison))
        signedIn = "other"
        val reopened = model()
        reopened.reconnect()
        assertFalse(reopened.retry())
        assertEquals(1, sent.size)
        signedIn = "pantry"
        reopened.reconnect()
        assertTrue(reopened.retry())
        assertEquals(sent.first(), sent.last())
        assertNull(store.load("endpoint", "pantry"))
    }

    @Test
    fun storageFailurePreventsSending() = runTest {
        val store = MemoryStore(failOnSave = true)
        val model = CookingViewModel("endpoint", store, { "pantry" }) { _, _, _ ->
            error("Must not send without a saved action")
        }
        model.reconnect()
        assertFalse(model.madeIt(detail, comparison))
        assertEquals("Could not save this cooking action. Nothing was sent.", model.message)
    }

    @Test
    fun scopeLookupFailureDoesNotSendOrReplaceAStoredIntent() = runTest {
        val store = MemoryStore()
        var failLookup = false
        val model = CookingViewModel("endpoint", store, {
            check(!failLookup)
            "pantry"
        }) { _, _, _ -> error("Must verify scope before sending") }
        val saved = PendingCookingAction("existing-key", detail.id, "version")
        store.save("endpoint", "pantry", saved)
        model.reconnect()
        failLookup = true
        assertFalse(model.retry())
        assertEquals(saved, store.load("endpoint", "pantry"))
        assertEquals(saved, model.pending)
    }

    @Test
    fun conflictsDoNotGenerateReplacementRequests() = runTest {
        for (code in listOf("PANTRY_SCOPE_MISMATCH", "IDEMPOTENCY_CONFLICT")) {
            val store = MemoryStore()
            val saved = PendingCookingAction("existing-key", detail.id, "version")
            store.save("endpoint", "pantry", saved)
            val sent = mutableListOf<String>()
            val model = CookingViewModel("endpoint", store, { "pantry" }) { _, key, _ ->
                sent += key
                throw PantryApiException(409, PantryProblem(code))
            }
            model.reconnect()
            model.retry()
            assertEquals(listOf(saved.key), sent)
            assertNull(model.pending)
            assertEquals(saved.takeIf { code == "PANTRY_SCOPE_MISMATCH" }, store.load("endpoint", "pantry"))
        }
    }

    @Test
    fun duplicateTapIsIgnoredAndDefinitiveRecipeChangeClearsTheIntent() = runTest {
        val store = MemoryStore()
        val started = CompletableDeferred<Unit>()
        val released = CompletableDeferred<Unit>()
        val model = CookingViewModel("endpoint", store, { "pantry" }) { id, key, request ->
            assertEquals(detail.recipeVersion, request.recipeVersion)
            started.complete(Unit)
            released.await()
            CookingResult("RECIPE_CHANGED", key, id, request.recipeVersion)
        }
        model.reconnect()
        val firstTap = async { model.madeIt(detail, comparison) }
        started.await()
        assertFalse(model.madeIt(detail, comparison))
        released.complete(Unit)
        assertTrue(firstTap.await())
        assertNull(store.load("endpoint", "pantry"))
        assertEquals("This recipe changed. Refresh it before trying again.", model.message)
    }

    private val detail = RecipeDetail("recipe", "Chicken", 2, emptyList(), emptyList(), "version")
    private val comparison = RecipeAvailability("recipe", emptyList(), "version", "pantry")

    private class MemoryStore(private val failOnSave: Boolean = false) : PendingCookingActionStore {
        private val records = mutableMapOf<Pair<String, String>, PendingCookingAction>()
        override fun load(endpoint: String, pantryScope: String) = records[endpoint to pantryScope]
        override fun save(endpoint: String, pantryScope: String, action: PendingCookingAction) {
            check(!failOnSave)
            records[endpoint to pantryScope] = action
        }
        override fun clear(endpoint: String, pantryScope: String) {
            records.remove(endpoint to pantryScope)
        }
    }
}
