package com.givemeameal.recipes

import com.givemeameal.network.RecipeDetail
import com.givemeameal.network.RecipeSummary
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class RecipeCatalogueViewModelTest {
    @Test
    fun catalogueRetryAndDetailSelectionAreIndependent() = runTest {
        val summary = RecipeSummary("recipe", "Chicken", 2)
        var fail = true
        val model = RecipeCatalogueViewModel(
            list = { if (fail) error("offline") else listOf(summary) },
            recipeDetail = { id -> RecipeDetail(id, "Chicken", 2, emptyList(), emptyList()) },
            availability = { emptyList() }
        )
        model.loadCatalogue()
        assertIs<RecipeLoad.Failed>(model.catalogue)
        fail = false
        model.loadCatalogue()
        assertEquals(listOf(summary), assertIs<RecipeLoad.Ready<List<RecipeSummary>>>(model.catalogue).value)
        model.select("recipe")
        model.loadDetail("recipe")
        assertEquals("recipe", assertIs<RecipeLoad.Ready<RecipeDetail>>(model.detail).value.id)
    }
}
