package com.givemeameal.proposals

import androidx.compose.runtime.*
import com.givemeameal.network.*
import kotlinx.coroutines.*
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Review state and retry identity live independently from rendering the form. */
@OptIn(ExperimentalUuidApi::class)
class ProposalViewModel(private val scope: CoroutineScope) {
    var instruction by mutableStateOf("")
    var draft by mutableStateOf<ProposalDraft?>(null)
    var updates by mutableStateOf(emptyList<ProposalItemEdit>())
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var refreshRequired by mutableStateOf(false)
        private set
    var expired by mutableStateOf(false)
    var ingredientChoices by mutableStateOf(emptyMap<String, List<Ingredient>>())
    var availableTargets by mutableStateOf(emptyMap<String, List<StockItem>>())
    private var retry: Pair<Any, String>? = null

    fun load(value: ProposalDraft) {
        draft = value
        ingredientChoices = value.items.associate { it.id to it.candidates.ingredients }
        availableTargets = value.items.filter { it.ingredientId != null && it.candidates.stock.isNotEmpty() }
            .associate { it.ingredientId!! to it.candidates.stock }
        updates = value.items.map { item ->
            ProposalItemEdit(item.id, item.operation, item.ingredientId, item.ingredientName, item.quantity,
                item.unit, item.location, item.expiryDate, item.stockId.takeIf { item.selection == "EXPLICIT" })
        }
        refreshRequired = false
    }

    fun run(payload: Any, operation: suspend (String) -> Unit) {
        if (busy) return
        val command = retry?.takeIf { it.first == payload } ?: (payload to Uuid.random().toString())
        retry = command
        busy = true
        error = null
        scope.launch {
            try {
                operation(command.second)
                retry = null
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: PantryApiException) {
                if (failure.status in 400..499 && failure.status !in setOf(408, 429)) retry = null
                refreshRequired = failure.problem?.code == "STALE_REVISION"
                expired = failure.status == 410
                error = when (failure.problem?.code) {
                    "INTERPRETATION_UNAVAILABLE" -> "Interpretation is unavailable. Try again later."
                    "PROPOSAL_EXPIRED" -> "This draft expired. Start a new draft."
                    "TARGET_REQUIRED", "TARGET_CHANGED" -> "Stock changed. Review the selected entry and save the draft again."
                    "INSUFFICIENT_STOCK" -> "There isn’t enough stock for every change. Edit the draft and try again."
                    "STALE_REVISION" -> "This draft changed. Load its latest version."
                    else -> "The pantry couldn’t complete the request."
                }
            } catch (_: Exception) {
                error = "Couldn’t reach the pantry. Try again."
            } finally {
                busy = false
            }
        }
    }
}
