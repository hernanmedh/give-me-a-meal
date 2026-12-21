package com.givemeameal.network

import kotlinx.serialization.Serializable

@Serializable
internal data class RecipePage(val items: List<RecipeSummary>)

@Serializable
data class RecipeSummary(val id: String, val title: String, val servings: Int, val canMake: Boolean? = null)

@Serializable
data class RecipeDetail(
    val id: String,
    val title: String,
    val servings: Int,
    val ingredients: List<RecipeRequirement>,
    val steps: List<RecipeStep>
)

@Serializable
data class RecipeRequirement(val ingredientId: String, val name: String, val quantity: String, val unit: String)

@Serializable
data class RecipeStep(val position: Int, val instruction: String)

@Serializable
internal data class RecipeAvailability(val recipeId: String, val items: List<RecipeAvailabilityItem>)

@Serializable
data class RecipeAvailabilityItem(
    val ingredientId: String,
    val status: RecipeAvailabilityStatus,
    val requiredQuantity: String,
    val shortageQuantity: String,
    val unit: String,
    val otherUnitStockPresent: Boolean
)

@Serializable
enum class RecipeAvailabilityStatus { AVAILABLE, PARTLY_AVAILABLE, MISSING }
