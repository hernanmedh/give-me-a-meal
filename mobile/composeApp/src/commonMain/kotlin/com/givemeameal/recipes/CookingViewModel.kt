package com.givemeameal.recipes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.givemeameal.network.CookingRequest
import com.givemeameal.network.CookingResult
import com.givemeameal.network.PantryApiException
import com.givemeameal.network.RecipeAvailability
import com.givemeameal.network.RecipeDetail
import kotlinx.coroutines.CancellationException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
internal class CookingViewModel(
    private val endpoint: String,
    private val store: PendingCookingActionStore,
    private val scopeLookup: suspend () -> String?,
    private val submit: suspend (String, String, CookingRequest) -> CookingResult
) {
    var scope by mutableStateOf<String?>(null)
        private set
    var pending by mutableStateOf<PendingCookingAction?>(null)
        private set
    var preview by mutableStateOf<CookingResult?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    suspend fun reconnect() {
        if (busy) return
        busy = true
        try {
            val verified = scopeLookup()
            pending = verified?.let { store.load(endpoint, it) }
            scope = verified
            message = when {
                verified == null -> "Open your pantry before recording a recipe."
                pending != null -> "A cooking action is waiting for its result."
                else -> null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            scope = null
            message = "Could not check for a pending cooking action."
        } finally {
            busy = false
        }
    }

    fun canCook(detail: RecipeDetail, comparison: RecipeAvailability?): Boolean =
        !busy && pending == null && preview == null && scope != null && comparison != null && comparison.pantryScope == scope &&
                detail.recipeVersion != null && comparison.recipeVersion == detail.recipeVersion &&
                comparison.recipeId == detail.id

    suspend fun madeIt(detail: RecipeDetail, comparison: RecipeAvailability?): Boolean {
        if (!canCook(detail, comparison)) return false
        return run(PendingCookingAction(Uuid.random().toString(), detail.id, checkNotNull(detail.recipeVersion)))
    }

    suspend fun confirm(): Boolean {
        val proposal = preview ?: return false
        if (busy || pending != null) return false
        return run(PendingCookingAction(checkNotNull(proposal.confirmationKey), proposal.recipeId,
            proposal.recipeVersion, proposal.actionId))
    }

    fun cancelPreview() {
        if (!busy && pending == null) preview = null
    }

    suspend fun retry(): Boolean {
        if (busy) return false
        return pending?.let { run(it) } ?: false
    }

    private suspend fun run(action: PendingCookingAction): Boolean {
        val expected = scope ?: return false
        busy = true
        message = null
        try {
            if (scopeLookup() != expected) {
                scope = null
                pending = null
                preview = null
                message = "Reconnect to the pantry where you started this action."
                return false
            }
            if (pending == null) {
                try {
                    store.save(endpoint, expected, action)
                } catch (_: Exception) {
                    scope = null
                    message = "Could not save this cooking action. Nothing was sent."
                    return false
                }
                pending = action
                preview = null
            }
            val result = submit(action.recipeId, action.key,
                CookingRequest(action.recipeVersion, expected, action.confirmationOf))
            check(result.actionId == action.key && result.recipeId == action.recipeId)
            when (result.outcome) {
                "APPLIED" -> message = if (result.totals.all { it.deduct == "0.000" })
                    "Recipe recorded. No pantry stock changed." else "Recipe recorded. Pantry updated."
                "CONFIRMATION_REQUIRED" -> {
                    checkNotNull(result.confirmationKey)
                    preview = result
                }
                "RECIPE_CHANGED" -> message = "This recipe changed. Refresh it before trying again."
                else -> error("Unknown cooking result")
            }
            store.clear(endpoint, expected)
            pending = null
            return result.outcome == "APPLIED" || result.outcome == "RECIPE_CHANGED"
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: PantryApiException) {
            when {
                error.problem?.code == "PANTRY_SCOPE_MISMATCH" -> {
                    scope = null
                    pending = null
                    message = "Reconnect to the pantry where you started this action."
                }
                error.problem?.code == "IDEMPOTENCY_CONFLICT" || error.status == 400 -> {
                    // Clear only the definitively rejected request. A failed local clear leaves it recoverable.
                    val cleared = runCatching { store.clear(endpoint, expected) }.isSuccess
                    if (cleared) pending = null
                    message = "This cooking request was rejected. Refresh the recipe and pantry."
                    return cleared
                }
                else -> message = "Could not check the result. Retry the same cooking action."
            }
        } catch (_: Exception) {
            message = if (pending == null) "Could not verify the pantry. Nothing was sent."
                else "Could not check the result. Retry the same cooking action."
        } finally {
            busy = false
        }
        return false
    }
}
