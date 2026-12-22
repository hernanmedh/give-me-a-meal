package com.givemeameal.recipes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.givemeameal.network.RecipeAvailabilityItem
import com.givemeameal.network.RecipeAvailability
import com.givemeameal.network.RecipeDetail
import com.givemeameal.network.RecipeSummary
import kotlinx.coroutines.CancellationException

internal sealed interface RecipeLoad<out T> {
    data object Loading : RecipeLoad<Nothing>
    data object Failed : RecipeLoad<Nothing>
    data class Ready<T>(val value: T) : RecipeLoad<T>
}

internal class RecipeCatalogueViewModel(
    private val list: suspend () -> List<RecipeSummary>,
    private val recipeDetail: suspend (String) -> RecipeDetail,
    private val availability: suspend (String) -> List<RecipeAvailabilityItem>,
    private val reviewedAvailability: (suspend (String) -> RecipeAvailability)? = null
) {
    var selectedId by mutableStateOf<String?>(null)
        private set
    var catalogue by mutableStateOf<RecipeLoad<List<RecipeSummary>>>(RecipeLoad.Loading)
        private set
    var detail by mutableStateOf<RecipeLoad<RecipeDetail>>(RecipeLoad.Loading)
        private set
    var comparison by mutableStateOf<RecipeLoad<List<RecipeAvailabilityItem>>>(RecipeLoad.Loading)
        private set
    var review by mutableStateOf<RecipeAvailability?>(null)
        private set
    private var selection = 0

    fun select(id: String?) {
        selection++
        selectedId = id
        detail = RecipeLoad.Loading
        comparison = RecipeLoad.Loading
        review = null
    }

    suspend fun loadCatalogue() {
        catalogue = RecipeLoad.Loading
        catalogue = load { list() }
    }

    suspend fun loadDetail(id: String) {
        if (selectedId != id) return
        val current = selection
        detail = RecipeLoad.Loading
        val response = load { recipeDetail(id) }
        if (selection == current) detail = response
    }

    suspend fun compare(id: String) {
        if (selectedId != id) return
        val current = selection
        comparison = RecipeLoad.Loading
        review = null
        val response = load { reviewedAvailability?.invoke(id) ?: RecipeAvailability(id, availability(id)) }
        if (selection != current) return
        comparison = when (response) {
            is RecipeLoad.Ready -> {
                review = response.value
                RecipeLoad.Ready(response.value.items)
            }
            RecipeLoad.Failed -> RecipeLoad.Failed
            RecipeLoad.Loading -> RecipeLoad.Loading
        }
    }

    fun invalidateComparison() {
        review = null
        comparison = RecipeLoad.Loading
    }

    private suspend fun <T> load(request: suspend () -> T): RecipeLoad<T> = try {
        RecipeLoad.Ready(request())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        RecipeLoad.Failed
    }
}
