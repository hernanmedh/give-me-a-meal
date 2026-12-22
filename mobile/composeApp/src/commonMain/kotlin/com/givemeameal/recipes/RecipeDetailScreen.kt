package com.givemeameal.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.givemeameal.network.RecipeAvailabilityItem
import com.givemeameal.network.RecipeAvailabilityStatus
import com.givemeameal.network.RecipeDetail

@Composable
internal fun RecipeDetailScreen(
    state: RecipeLoad<RecipeDetail>,
    comparison: RecipeLoad<List<RecipeAvailabilityItem>>,
    back: () -> Unit,
    retryDetail: () -> Unit,
    retryComparison: () -> Unit,
    cookingControls: @Composable (RecipeDetail) -> Unit = {}
) {
    LazyColumn(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = back) { Text("Back to recipes") } }
        when (state) {
            RecipeLoad.Loading -> item { CircularProgressIndicator() }
            RecipeLoad.Failed -> item { RecipeRetry("This recipe could not be loaded.", retryDetail) }
            is RecipeLoad.Ready -> {
                val recipe = state.value
                item {
                    Text(recipe.title, style = MaterialTheme.typography.headlineMedium)
                    Text("Serves ${recipe.servings}")
                    cookingControls(recipe)
                }
                item { Text("Ingredients", style = MaterialTheme.typography.titleLarge) }
                val coverage = when (comparison) {
                    RecipeLoad.Loading -> {
                        item { Text("Checking your pantry…") }
                        emptyMap()
                    }
                    RecipeLoad.Failed -> {
                        item { RecipeRetry("Pantry comparison is unavailable.", retryComparison) }
                        emptyMap()
                    }
                    is RecipeLoad.Ready -> comparison.value.associateBy { it.ingredientId }
                }
                items(recipe.ingredients, key = { it.ingredientId }) { ingredient ->
                    Column {
                        Text("${ingredient.name} · ${recipeQuantity(ingredient.quantity, ingredient.unit)}")
                        coverage[ingredient.ingredientId]?.let { AvailabilityText(it) }
                    }
                }
                item { Text("Instructions", style = MaterialTheme.typography.titleLarge) }
                items(recipe.steps, key = { it.position }) { step ->
                    Text("${step.position}. ${step.instruction}")
                }
            }
        }
    }
}

@Composable
private fun AvailabilityText(item: RecipeAvailabilityItem) {
    when (item.status) {
        RecipeAvailabilityStatus.AVAILABLE -> Text("Available")
        RecipeAvailabilityStatus.PARTLY_AVAILABLE ->
            Text("Partly available · Need ${recipeQuantity(item.shortageQuantity, item.unit)}")
        RecipeAvailabilityStatus.MISSING ->
            Text("Missing · Need ${recipeQuantity(item.shortageQuantity, item.unit)}")
    }
    if (item.otherUnitStockPresent) Text("Your pantry has this ingredient in a different unit.")
}
