package com.givemeameal.pantry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.givemeameal.network.PantryApiClient
import com.givemeameal.network.PantryApiException
import com.givemeameal.network.StockChange
import com.givemeameal.network.StockItem
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private enum class Action(val label: String) {
    CONSUME("Consume"), DISCARD("Discard"), SET("Set quantity"), CORRECT("Correct")
}

@OptIn(ExperimentalUuidApi::class)
@Composable
fun AdjustStockScreen(api: PantryApiClient, entry: StockItem, back: () -> Unit, showHistory: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var current by remember(entry) { mutableStateOf(entry) }
    var action by remember { mutableStateOf(Action.CONSUME) }
    var quantity by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(entry.unit) }
    var location by remember { mutableStateOf(entry.location) }
    var expiry by remember { mutableStateOf(entry.expiryDate.orEmpty()) }
    var ingredientName by remember { mutableStateOf("") }
    var candidates by remember { mutableStateOf(emptyList<com.givemeameal.network.Ingredient>()) }
    var ingredientId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var conflict by remember { mutableStateOf(false) }
    var survivor by remember { mutableStateOf<String?>(null) }
    var command by remember { mutableStateOf<Pair<StockChange, String>?>(null) }

    fun run(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                operation()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: PantryApiException) {
                if (failure.status in 400..499 && failure.status !in listOf(408, 429)) command = null
                survivor = failure.problem?.resolvedStockId
                conflict = failure.problem?.code in listOf("STALE_REVISION", "TARGET_CHANGED", "INSUFFICIENT_STOCK")
                error = failure.problem?.detail ?: "The pantry couldn’t apply the change."
            } catch (_: Exception) {
                error = "Couldn’t reach the pantry. Try again."
            } finally {
                busy = false
            }
        }
    }

    val correctionHasChanges = quantity.isNotBlank() || unit != current.unit || location != current.location ||
        expiry.trim() != current.expiryDate.orEmpty() || ingredientId != null
    val submitEnabled = !busy && !conflict && survivor == null &&
        if (action == Action.CORRECT) {
            correctionHasChanges && (unit == current.unit || quantity.isNotBlank()) &&
                (ingredientName.isBlank() || ingredientId != null)
        } else quantity.isNotBlank()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = back, enabled = !busy) { Text("Back to stock") }
        Text(current.ingredientName, style = MaterialTheme.typography.headlineMedium)
        Text("${current.quantity} ${current.unit} · ${current.location ?: "Unspecified"}")
        Picker("Action", action, Action.entries.map { it to it.label }, !busy) { action = it }
        OutlinedTextField(quantity, { quantity = it }, label = { Text("Quantity") },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
        if (action == Action.CORRECT) {
            OutlinedTextField(ingredientName, {
                ingredientName = it
                ingredientId = null
                candidates = emptyList()
            }, label = { Text("Replacement ingredient (optional)") }, singleLine = true, enabled = !busy)
            if (ingredientName.isNotBlank() && ingredientId == null) {
                TextButton(onClick = {
                    run {
                        candidates = api.resolve(ingredientName.trim()).candidates
                        if (candidates.isEmpty()) error = "No known ingredient matches this name."
                    }
                }, enabled = !busy) { Text("Find ingredient") }
            }
            candidates.forEach { candidate ->
                TextButton(onClick = {
                    ingredientId = candidate.id
                    ingredientName = candidate.name
                    candidates = emptyList()
                }, enabled = !busy) { Text(candidate.name) }
            }
            Picker("Unit", unit, listOf("count", "g", "kg", "mL", "L").map { it to it }, !busy) { unit = it }
            Picker("Location", location, locations, !busy) { location = it }
            OutlinedTextField(expiry, { expiry = it }, label = { Text("Expiry date") },
                placeholder = { Text("YYYY-MM-DD or blank to clear") }, singleLine = true, enabled = !busy)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        survivor?.let { id -> TextButton(onClick = { showHistory(id) }) { Text("Open resulting history") } }
        if (conflict) TextButton(onClick = {
            run {
                current = api.stockEntry(current.id)
                conflict = false
            }
        }, enabled = !busy) { Text("Review current stock") }
        Button(onClick = {
            val change = when (action) {
                Action.CONSUME, Action.DISCARD -> StockChange(HttpMethod.Post, "/deductions", buildJsonObject {
                    put("operation", action.name)
                    put("quantity", quantity.trim())
                    put("unit", current.unit)
                    put("reviewedKey", buildJsonObject {
                        put("ingredientId", current.ingredientId)
                        put("unit", current.unit)
                        put("location", current.location)
                        put("expiryDate", current.expiryDate)
                    })
                })
                Action.SET -> StockChange(HttpMethod.Put, "/quantity", buildJsonObject {
                    put("expectedRevision", current.revision)
                    put("unit", current.unit)
                    put("quantity", quantity.trim())
                })
                Action.CORRECT -> StockChange(HttpMethod.Patch, "", buildJsonObject {
                    put("expectedRevision", current.revision)
                    ingredientId?.let { put("ingredientId", it) }
                    if (quantity.isNotBlank()) put("quantity", quantity.trim())
                    if (unit != current.unit) put("unit", unit)
                    if (location != current.location) put("location", location)
                    if (expiry.trim() != current.expiryDate.orEmpty()) {
                        if (expiry.isBlank()) put("expiryDate", JsonNull) else put("expiryDate", expiry.trim())
                    }
                })
            }
            run {
                val submitted = command?.takeIf { it.first == change } ?: (change to Uuid.random().toString())
                command = submitted
                val result = api.adjust(current.id, change, submitted.second)
                command = null
                if (result.mergedFromStockId != null) showHistory(result.stock.id) else back()
            }
        }, enabled = submitEnabled) { Text(action.label) }
    }
}
