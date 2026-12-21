package com.givemeameal.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.givemeameal.network.RecipeSummary

@Composable
internal fun RecipeCatalogueScreen(
    state: RecipeLoad<List<RecipeSummary>>, back: () -> Unit, retry: () -> Unit, open: (String) -> Unit
) {
    LazyColumn(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = back) { Text("Back to pantry") } }
        item { Text("Recipes", style = MaterialTheme.typography.headlineMedium) }
        when (state) {
            RecipeLoad.Loading -> item { CircularProgressIndicator() }
            RecipeLoad.Failed -> item { RecipeRetry("Recipes could not be loaded.", retry) }
            is RecipeLoad.Ready -> {
                val recipes = state.value
                when {
                    recipes.isEmpty() -> item { Text("No recipes are available yet.") }
                    recipes.any { it.canMake == null } -> {
                        item { RecipeRetry("Pantry comparison is unavailable.", retry) }
                        recipeRows(recipes, open)
                    }
                    else -> {
                        val (ready, other) = recipes.partition { it.canMake == true }
                        item { Text("You can make now", style = MaterialTheme.typography.titleLarge) }
                        if (ready.isEmpty()) item { Text("No recipes match your pantry right now.") }
                        recipeRows(ready, open)
                        if (other.isNotEmpty()) {
                            item { Text("Other recipes", style = MaterialTheme.typography.titleLarge) }
                            recipeRows(other, open)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.recipeRows(recipes: List<RecipeSummary>, open: (String) -> Unit) {
    items(recipes, key = { it.id }) { recipe ->
        Column(Modifier.fillMaxWidth().clickable { open(recipe.id) }.padding(vertical = 12.dp)) {
            Text(recipe.title, style = MaterialTheme.typography.titleMedium)
            Text("Serves ${recipe.servings}")
        }
    }
}

@Composable
internal fun RecipeRetry(message: String, retry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(message)
        OutlinedButton(onClick = retry) { Text("Retry") }
    }
}
