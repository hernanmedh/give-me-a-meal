package com.givemeameal.recipes

import com.givemeameal.network.RecipeAvailabilityItem
import com.givemeameal.network.RecipeAvailabilityStatus
import com.givemeameal.network.RecipeDetail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class RecipeAvailabilityViewModelTest {
    @Test
    fun detailSurvivesFailureAndRetryLoadsFreshComparison() = runTest {
        var failing = true
        val missing = RecipeAvailabilityItem("chicken", RecipeAvailabilityStatus.MISSING, "500.000", "500.000", "g", true)
        val model = RecipeCatalogueViewModel(
            list = { emptyList() },
            recipeDetail = { RecipeDetail(it, "Chicken", 2, emptyList(), emptyList()) },
            availability = { if (failing) error("offline") else listOf(missing) }
        )
        model.select("recipe")
        model.loadDetail("recipe")
        model.compare("recipe")
        assertIs<RecipeLoad.Failed>(model.comparison)
        assertIs<RecipeLoad.Ready<RecipeDetail>>(model.detail)
        failing = false
        model.compare("recipe")
        assertEquals(listOf(missing), assertIs<RecipeLoad.Ready<List<RecipeAvailabilityItem>>>(model.comparison).value)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun ignoresDelayedComparisonAfterReopeningTheSameRecipe() = runTest {
        val pending = CompletableDeferred<List<RecipeAvailabilityItem>>()
        val model = RecipeCatalogueViewModel({ emptyList() }, { error("unused") }, { pending.await() })
        model.select("recipe")
        launch { model.compare("recipe") }
        runCurrent()
        model.select(null)
        model.select("recipe")
        pending.complete(emptyList())
        runCurrent()
        assertIs<RecipeLoad.Loading>(model.comparison)
    }
}
