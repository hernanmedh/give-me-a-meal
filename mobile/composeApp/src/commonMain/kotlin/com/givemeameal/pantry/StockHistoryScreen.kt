package com.givemeameal.pantry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.givemeameal.network.InventoryEvent
import com.givemeameal.network.PantryApiClient
import com.givemeameal.network.PantryApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun StockHistoryScreen(api: PantryApiClient, stockId: String?, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var events by remember(stockId) { mutableStateOf(emptyList<InventoryEvent>()) }
    var next by remember(stockId) { mutableStateOf<String?>(null) }
    var busy by remember(stockId) { mutableStateOf(false) }
    var error by remember(stockId) { mutableStateOf<String?>(null) }
    fun load(cursor: String?) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                error = null
                val page = api.history(stockId, cursor)
                events = if (cursor == null) page.items else events + page.items
                next = page.nextCursor
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: PantryApiException) {
                if (failure.problem?.code == "HISTORY_CHANGED") next = null
                error = failure.problem?.detail ?: "Couldn’t load history."
            } catch (_: Exception) {
                error = "Couldn’t load history."
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(stockId) { load(null) }
    LazyColumn(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            TextButton(onClick = back) { Text("Back to stock") }
            Text("Inventory history", style = MaterialTheme.typography.headlineMedium)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (error != null) TextButton(onClick = { load(null) }, enabled = !busy) { Text("Refresh history") }
            if (!busy && error == null && events.isEmpty()) Text("No inventory changes yet.")
        }
        items(events, key = { it.eventId }) { event ->
            Text("${event.action} · ${event.after.ingredientName}", style = MaterialTheme.typography.titleMedium)
            event.before?.let { Text("Before: ${it.ingredientName}, ${it.quantity} ${it.unit}") }
            Text("After: ${event.after.ingredientName}, ${event.after.quantity} ${event.after.unit}")
            event.quantityDelta?.let { Text("Change: $it ${event.deltaUnit.orEmpty()}") }
            Text(event.recipeTitle?.let { "Cooked $it · ${event.occurredAt}" }
                ?: "${event.source} · ${event.occurredAt}")
            Text("Actor: ${event.actorId}")
            Text("Entry: ${event.originalStockId}")
            event.merge?.let { Text("Merged ${it.sourceId} into ${it.resultId}") }
        }
        next?.let { cursor ->
            item { TextButton(onClick = { load(cursor) }, enabled = !busy) { Text("Load more") } }
        }
    }
}
