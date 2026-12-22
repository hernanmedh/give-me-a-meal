package com.givemeameal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.givemeameal.network.PantryApiClient
import com.givemeameal.network.PantrySession
import com.givemeameal.network.StockItem
import com.givemeameal.proposals.ProposalReviewScreen
import com.givemeameal.pantry.AdjustStockScreen
import com.givemeameal.pantry.StockHistoryScreen
import com.givemeameal.pantry.StockScreen
import com.givemeameal.pantry.StockViewModel
import com.givemeameal.recipes.RecipeCatalogueScreen
import com.givemeameal.recipes.RecipeCatalogueViewModel
import com.givemeameal.recipes.RecipeDetailScreen
import com.givemeameal.recipes.RecipeLoad
import com.givemeameal.recipes.CookingViewModel
import com.givemeameal.recipes.PendingCookingActionStore
import com.givemeameal.recipes.recipeQuantity
import kotlinx.coroutines.launch

@Composable
fun PantryApp(initialSession: PantrySession? = null, allowDeveloperConnection: Boolean = false,
              cookingStore: PendingCookingActionStore? = null,
              onDisconnect: () -> Unit = {}) {
    var session by remember(initialSession) { mutableStateOf(initialSession) }
    MaterialTheme {
        Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
            when {
                session != null -> ConnectedPantry(session!!, cookingStore) { onDisconnect(); session = null }
                allowDeveloperConnection -> DeveloperConnection { session = it }
                else -> Text("Connect an authenticated pantry session to view your stock.",
                    modifier = Modifier.padding(20.dp))
            }
        }
    }
}

@Composable
private fun ConnectedPantry(session: PantrySession, cookingStore: PendingCookingActionStore?, disconnect: (() -> Unit)?) {
    val http = remember(session) { PantryApiClient.httpClient() }
    DisposableEffect(http) { onDispose { http.close() } }
    val scope = rememberCoroutineScope()
    val api = remember(session) { PantryApiClient(http, session) }
    val model = remember(api) { StockViewModel(api, scope) }
    var adjusting by remember(session) { mutableStateOf<StockItem?>(null) }
    var proposalOpen by remember(session) { mutableStateOf(false) }
    var historyOpen by remember(session) { mutableStateOf(false) }
    var historyId by remember(session) { mutableStateOf<String?>(null) }
    var recipesOpen by remember(session) { mutableStateOf(false) }
    val showHistory: (String?) -> Unit = {
        historyId = it
        historyOpen = true
    }
    LaunchedEffect(model) { model.refresh() }
    val entry = adjusting
    when {
        recipesOpen -> Recipes(api, session.baseUrl, cookingStore, { model.refresh() }) { recipesOpen = false }
        proposalOpen -> ProposalReviewScreen(api, model.items) {
            proposalOpen = false
            model.refresh()
        }
        historyOpen -> StockHistoryScreen(api, historyId) {
            historyOpen = false
            adjusting = null
            model.refresh()
        }
        entry != null -> AdjustStockScreen(api, entry, back = {
            adjusting = null
            model.refresh()
        }, showHistory = showHistory)
        else -> StockScreen(model, disconnect, showHistory, describe = { proposalOpen = true },
            recipes = { recipesOpen = true }) { adjusting = it }
    }
}

@Composable
private fun Recipes(api: PantryApiClient, endpoint: String, store: PendingCookingActionStore?,
                    pantryChanged: () -> Unit, back: () -> Unit) {
    val model = remember(api) {
        RecipeCatalogueViewModel(api::recipes, api::recipe, api::recipeAvailability, api::recipeComparison)
    }
    val cooking = remember(api, store) {
        store?.let { CookingViewModel(endpoint, it, api::pantryScope, api::recordCooking) }
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(cooking) { cooking?.reconnect() }
    var catalogueAttempt by remember(model) { mutableStateOf(0) }
    var detailAttempt by remember(model) { mutableStateOf(0) }
    var comparisonAttempt by remember(model) { mutableStateOf(0) }
    val id = model.selectedId
    fun refreshAfterCooking() {
        model.invalidateComparison()
        detailAttempt++
        comparisonAttempt++
        catalogueAttempt++
        pantryChanged()
    }
    Column {
        if (cooking != null) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                cooking.message?.let { Text(it) }
                if (cooking.pending != null) {
                    TextButton(enabled = !cooking.busy, onClick = {
                        scope.launch { if (cooking.retry()) refreshAfterCooking() }
                    }) { Text("Retry cooking action") }
                } else if (cooking.scope == null && cooking.message != null) {
                    TextButton(enabled = !cooking.busy, onClick = { scope.launch { cooking.reconnect() } }) {
                        Text("Check pantry")
                    }
                }
                cooking.preview?.takeIf { it.recipeId != id }?.let { preview ->
                    TextButton(onClick = { model.select(preview.recipeId) }) { Text("Review cooking deductions") }
                    TextButton(onClick = cooking::cancelPreview) { Text("Cancel cooking preview") }
                }
            }
        }
        if (id == null) {
            LaunchedEffect(model, catalogueAttempt) { model.loadCatalogue() }
            RecipeCatalogueScreen(model.catalogue, back, { catalogueAttempt++ }, model::select)
        } else {
            LaunchedEffect(model, id, detailAttempt) { model.loadDetail(id) }
            if (model.detail is RecipeLoad.Ready) {
                LaunchedEffect(model, id, comparisonAttempt) { model.compare(id) }
            }
            RecipeDetailScreen(model.detail, model.comparison, { model.select(null) },
                { detailAttempt++ }, { comparisonAttempt++ }) { detail ->
                if (cooking != null) {
                    Text("Record this recipe for ${detail.servings} servings and deduct pantry stock.")
                    val preview = cooking.preview?.takeIf { it.recipeId == detail.id }
                    if (preview == null) {
                        Button(enabled = cooking.canCook(detail, model.review), onClick = {
                            scope.launch { if (cooking.madeIt(detail, model.review)) refreshAfterCooking() }
                        }) { Text("Made it") }
                    } else {
                        Text("Review these pantry deductions before recording this recipe.")
                        val names = detail.ingredients.associate { it.ingredientId to it.name }
                        for (total in preview.totals) {
                            val name = names[total.ingredientId] ?: total.ingredientId
                            Text("$name · Deduct ${recipeQuantity(total.deduct, total.unit)} · Missing ${recipeQuantity(total.missing, total.unit)}")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !cooking.busy, onClick = {
                                scope.launch { if (cooking.confirm()) refreshAfterCooking() }
                            }) { Text("Confirm") }
                            TextButton(onClick = cooking::cancelPreview) { Text("Cancel") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperConnection(connect: (PantrySession) -> Unit) {
    var url by remember { mutableStateOf("http://10.0.2.2:8080") }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Connect to a development pantry", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = url, onValueChange = { url = it; error = false }, label = { Text("API URL") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri
            )
        )
        OutlinedTextField(
            value = token, onValueChange = { token = it; error = false }, label = { Text("Access token") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        if (error) {
            Text("Enter a valid HTTPS API URL or the Android emulator’s local address and a valid token format.",
                color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = {
            val session = try {
                PantrySession(url, token.trim(), allowEmulatorHttp = true)
            } catch (_: IllegalArgumentException) {
                error = true
                null
            }
            if (session != null) {
                token = ""
                connect(session)
            }
        }, enabled = url.isNotBlank() && token.isNotBlank()) {
            Text("Connect")
        }
    }
}
