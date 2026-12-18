package com.givemeameal.pantry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.givemeameal.network.AddStock
import com.givemeameal.network.Ingredient
import com.givemeameal.network.IngredientResolution
import com.givemeameal.network.PantryApiClient
import com.givemeameal.network.PantryApiException
import com.givemeameal.network.StockItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class StockViewModel(private val api: PantryApiClient, private val scope: CoroutineScope) {
    var items by mutableStateOf<List<StockItem>>(emptyList())
        private set
    var nextCursor by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var name by mutableStateOf("")
        private set
    var selected by mutableStateOf<Ingredient?>(null)
        private set
    var resolution by mutableStateOf<IngredientResolution?>(null)
        private set
    var quantity by mutableStateOf("")
    var unit by mutableStateOf("count")
    var location by mutableStateOf<String?>(null)
    var expiryDate by mutableStateOf("")

    private var ingredientCommand: Pair<String, String>? = null
    private var stockCommand: Pair<AddStock, String>? = null

    fun nameChanged(value: String) {
        name = value
        selected = null
        resolution = null
    }

    fun select(ingredient: Ingredient) {
        selected = ingredient
        name = ingredient.name
        resolution = null
    }

    fun refresh() = launch { loadFirstPage() }

    fun loadMore() {
        val cursor = nextCursor ?: return
        launch {
            val page = api.stock(cursor)
            items = (items + page.items).distinctBy(StockItem::id)
            nextCursor = page.nextCursor
        }
    }

    fun resolve() {
        val submitted = name.trim()
        if (submitted.isEmpty()) return
        launch {
            val result = api.resolve(submitted)
            if (result.status == "MATCHED" && result.candidates.size == 1) {
                select(result.candidates.single())
            } else {
                resolution = result
            }
        }
    }

    fun createIngredient() {
        if (resolution?.status != "UNKNOWN") return
        val submitted = name.trim()
        launch {
            val command = ingredientCommand?.takeIf { it.first == submitted } ?: (submitted to commandId())
            ingredientCommand = command
            try {
                select(api.createIngredient(submitted, command.second))
                ingredientCommand = null
            } catch (failure: PantryApiException) {
                if (!failure.retryable()) ingredientCommand = null
                if (failure.problem?.code == "INGREDIENT_ALREADY_KNOWN") {
                    resolution = IngredientResolution("AMBIGUOUS", failure.problem.candidates)
                }
                throw failure
            }
        }
    }

    fun add() {
        val ingredient = selected ?: return
        val submitted = AddStock(ingredient.id, quantity.trim(), unit, location, expiryDate.trim().ifEmpty { null })
        launch {
            val command = stockCommand?.takeIf { it.first == submitted } ?: (submitted to commandId())
            stockCommand = command
            val addition = try {
                api.addStock(submitted, command.second)
            } catch (failure: PantryApiException) {
                if (!failure.retryable()) stockCommand = null
                throw failure
            }
            stockCommand = null
            quantity = ""
            items = listOf(addition.stock) + items.filterNot { it.id == addition.stock.id }
            loaded = true
            nextCursor = null
            loadFirstPage()
        }
    }

    private suspend fun loadFirstPage() {
        val page = api.stock()
        items = page.items
        nextCursor = page.nextCursor
        loaded = true
    }

    private fun launch(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: PantryApiException) {
                error = when (failure.status) {
                    401 -> "Your session is no longer valid. Reconnect to your pantry."
                    else -> failure.problem?.detail ?: "The pantry couldn’t complete the request."
                }
            } catch (_: Exception) {
                error = "Couldn’t reach the pantry. Check your connection and try again."
            } finally {
                busy = false
            }
        }
    }

    private fun PantryApiException.retryable() = status >= 500 || status == 408 || status == 429

    @OptIn(ExperimentalUuidApi::class)
    private fun commandId() = Uuid.random().toString()
}
