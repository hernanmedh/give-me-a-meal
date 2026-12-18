package com.givemeameal.proposals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.givemeameal.network.Ingredient
import com.givemeameal.network.PantryApiClient
import com.givemeameal.network.ProposalItemEdit
import com.givemeameal.network.StockItem
import com.givemeameal.pantry.Picker
import com.givemeameal.pantry.locations

@Composable
fun ProposalReviewScreen(api: PantryApiClient, stock: List<StockItem>, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val model = remember(scope) { ProposalViewModel(scope) }
    with(model) {
        val current = draft
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = close, enabled = !busy) { Text("Back to stock") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (current == null) {
                Text("Describe a change", style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(instruction, { instruction = it }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    label = { Text("What changed?") }, placeholder = { Text("I bought two avocados and 500 g of chicken.") })
                Button(onClick = {
                    val text = instruction.trim()
                    run(text) { load(api.interpret(text, it)) }
                }, enabled = !busy && instruction.isNotBlank() && instruction.length <= 4000) { Text("Review changes") }
            } else {
                Text("Review changes", style = MaterialTheme.typography.headlineMedium)
                if (expired) {
                    Button(onClick = { draft = null; expired = false; error = null }) { Text("Start a new draft") }
                } else if (current.state != "PENDING") {
                    Text(if (current.state == "CONFIRMED") "Changes confirmed." else "Draft cancelled.")
                } else {
                    Text("Nothing has been applied yet.")
                    updates.forEachIndexed { index, item ->
                        val original = current.items[index]
                        HorizontalDivider()
                        Text("Change ${index + 1}", style = MaterialTheme.typography.titleMedium)
                        original.issues.forEach { Text(it.replace('_', ' ').lowercase(), color = MaterialTheme.colorScheme.error) }
                        fun update(value: ProposalItemEdit) {
                            updates = updates.toMutableList().apply { set(index, value) }
                        }
                        Picker("Action", item.operation, listOf("ADD" to "Add", "CONSUME" to "Consume",
                            "DISCARD" to "Discard"), !busy) { update(item.copy(operation = it, stockId = null)) }
                        OutlinedTextField(item.ingredientName.orEmpty(), {
                            ingredientChoices = ingredientChoices - item.id
                            update(item.copy(ingredientName = it, ingredientId = null, stockId = null))
                        }, label = { Text("Ingredient") }, enabled = !busy, singleLine = true)
                        if (item.ingredientId == null && !item.ingredientName.isNullOrBlank()) {
                            TextButton(onClick = {
                                run(listOf("ingredient", item.id, item.ingredientName)) {
                                    val matches = api.resolve(item.ingredientName.trim()).candidates
                                    if (matches.size == 1) {
                                        val match = matches.single()
                                        update(item.copy(ingredientId = match.id, ingredientName = match.name, stockId = null))
                                    } else {
                                        ingredientChoices = ingredientChoices + (item.id to matches)
                                        if (matches.isEmpty()) error = "No known ingredient matches. Add a private ingredient from the pantry first."
                                    }
                                }
                            }, enabled = !busy) { Text("Find ingredient") }
                            ingredientChoices[item.id].orEmpty().forEach { candidate ->
                                TextButton(onClick = {
                                    update(item.copy(ingredientId = candidate.id, ingredientName = candidate.name, stockId = null))
                                    ingredientChoices = ingredientChoices - item.id
                                }, enabled = !busy) { Text(candidate.name) }
                            }
                        }
                        OutlinedTextField(item.quantity.orEmpty(), { update(item.copy(quantity = it)) },
                            label = { Text("Quantity") }, enabled = !busy, singleLine = true)
                        Picker("Unit", item.unit, listOf("count", "g", "kg", "mL", "L").map { it to it },
                            !busy) { update(item.copy(unit = it)) }
                        if (item.operation == "ADD") {
                            Picker("Location", item.location, locations, !busy) { update(item.copy(location = it)) }
                            OutlinedTextField(item.expiryDate.orEmpty(), {
                                update(item.copy(expiryDate = it.ifBlank { null }))
                            }, label = { Text("Expiry (YYYY-MM-DD)") }, enabled = !busy, singleLine = true)
                        } else {
                            val ingredientId = item.ingredientId
                            val candidates = availableTargets[ingredientId] ?: stock.filter { it.ingredientId == ingredientId }
                            if (ingredientId != null) {
                                TextButton(onClick = {
                                    run("targets-$ingredientId") {
                                        val entries = mutableListOf<StockItem>()
                                        var cursor: String? = null
                                        do {
                                            val page = api.stock(cursor, ingredientId)
                                            entries += page.items
                                            cursor = page.nextCursor
                                        } while (cursor != null)
                                        availableTargets = availableTargets + (ingredientId to entries)
                                    }
                                }, enabled = !busy) { Text("Refresh stock choices") }
                            }
                            if (candidates.isNotEmpty()) {
                                Picker("Stock entry", item.stockId ?: original.stockId, candidates.map {
                                    it.id to "${it.quantity} ${it.unit} · ${it.location ?: "Unspecified"} · ${it.expiryDate ?: "No expiry"}"
                                }, !busy) { update(item.copy(stockId = it)) }
                            }
                        }
                    }
                    if (refreshRequired) TextButton(onClick = {
                        run("refresh") { load(api.proposal(current.id)) }
                    }, enabled = !busy) { Text("Load latest draft") }
                    Button(onClick = {
                        val edits = updates
                        run(listOf(current.id, current.revision, edits)) {
                            load(api.editProposal(current.id, current.revision, edits, it))
                        }
                    }, enabled = !busy && !refreshRequired) { Text("Save review") }
                    Button(onClick = {
                        run(listOf("confirm", current.id, current.revision)) {
                            api.confirmProposal(current.id, current.revision, it)
                            close()
                        }
                    }, enabled = !busy && !refreshRequired && current.items.all { it.issues.isEmpty() } &&
                        updates == current.items.map { item ->
                            ProposalItemEdit(item.id, item.operation, item.ingredientId, item.ingredientName, item.quantity,
                                item.unit, item.location, item.expiryDate, item.stockId.takeIf { item.selection == "EXPLICIT" })
                        }) { Text("Confirm changes") }
                    TextButton(onClick = {
                        run(listOf("cancel", current.id, current.revision)) {
                            load(api.cancelProposal(current.id, current.revision, it))
                        }
                    }, enabled = !busy && !refreshRequired) { Text("Cancel draft") }
                }
            }
        }
    }
}

