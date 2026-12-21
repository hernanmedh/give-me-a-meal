package com.givemeameal.pantry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.givemeameal.network.StockItem

internal val locations = listOf(
    "PANTRY" to "Pantry", "REFRIGERATOR" to "Refrigerator", "FREEZER" to "Freezer", null to "Unspecified"
)

@Composable
fun StockScreen(model: StockViewModel, disconnect: (() -> Unit)? = null,
                showHistory: (String?) -> Unit = {}, describe: () -> Unit = {}, recipes: () -> Unit = {},
                adjust: (StockItem) -> Unit = {}) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Your pantry", style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(top = 12.dp))
                disconnect?.let { TextButton(onClick = it) { Text("Disconnect") } }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = describe, enabled = !model.busy) { Text("Describe a change") }
                OutlinedButton(onClick = recipes) { Text("Recipes") }
            }
        }
        if (model.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        model.error?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add stock", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = model.name, onValueChange = model::nameChanged, enabled = !model.busy,
                    label = { Text("Ingredient") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (model.selected == null) {
                    OutlinedButton(onClick = model::resolve, enabled = !model.busy && model.name.isNotBlank()) {
                        Text("Find ingredient")
                    }
                } else {
                    Text("Selected: ${model.selected?.name}")
                }
                model.resolution?.let { result ->
                    if (result.status == "UNKNOWN") {
                        Text("No matching ingredient")
                        OutlinedButton(onClick = model::createIngredient, enabled = !model.busy) {
                            Text("Create private ingredient")
                        }
                    } else {
                        Text("Choose an ingredient")
                        result.candidates.forEach { candidate ->
                            TextButton(onClick = { model.select(candidate) }, enabled = !model.busy) {
                                Text(candidate.name)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = model.quantity, onValueChange = { model.quantity = it }, enabled = !model.busy,
                    label = { Text("Quantity") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picker("Unit", model.unit, listOf("count", "g", "kg", "mL", "L").map { it to it },
                        !model.busy) { model.unit = it }
                    Picker("Location", model.location, locations, !model.busy) { model.location = it }
                }
                OutlinedTextField(
                    value = model.expiryDate, onValueChange = { model.expiryDate = it }, enabled = !model.busy,
                    label = { Text("Expiry date (optional)") }, placeholder = { Text("YYYY-MM-DD") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Button(onClick = model::add,
                    enabled = !model.busy && model.selected != null && model.quantity.isNotBlank()) {
                    Text("Add to pantry")
                }
            }
        }
        item {
            HorizontalDivider()
            TextButton(onClick = { showHistory(null) }) { Text("Pantry history") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Available stock", style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 10.dp))
                TextButton(onClick = model::refresh, enabled = !model.busy) { Text("Refresh") }
            }
        }
        if (model.loaded && model.items.isEmpty()) item { Text("No ingredients in your pantry yet.") }
        for ((location, label) in locations) {
            val stock = model.items.filter { it.location == location }
            if (stock.isNotEmpty()) {
                item { Text(label, style = MaterialTheme.typography.titleMedium) }
                items(stock, key = { it.id }) { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.ingredientName)
                            entry.expiryDate?.let { expiry ->
                                Text(if (entry.expired) "Expired $expiry" else "Expires $expiry",
                                    color = if (entry.expired) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("${entry.quantity} ${entry.unit}")
                    }
                    Row {
                        TextButton(onClick = { adjust(entry) }, enabled = !model.busy) { Text("Adjust") }
                        TextButton(onClick = { showHistory(entry.id) }) { Text("History") }
                    }
                }
            }
        }
        if (model.nextCursor != null) item {
            OutlinedButton(onClick = model::loadMore, enabled = !model.busy) { Text("Load more") }
        }
    }
}

@Composable
internal fun <T> Picker(label: String, selected: T, options: List<Pair<T, String>>, enabled: Boolean,
                       onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
            Text(options.firstOrNull { it.first == selected }?.second.orEmpty())
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    onSelect(value)
                    expanded = false
                })
            }
        }
    }
}
