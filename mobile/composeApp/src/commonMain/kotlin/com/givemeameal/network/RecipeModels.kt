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
    val steps: List<RecipeStep>,
    val recipeVersion: String? = null
)

@Serializable
data class RecipeRequirement(val ingredientId: String, val name: String, val quantity: String, val unit: String)

@Serializable
data class RecipeStep(val position: Int, val instruction: String)

@Serializable
data class RecipeAvailability(
    val recipeId: String,
    val items: List<RecipeAvailabilityItem>,
    val recipeVersion: String? = null,
    val pantryScope: String? = null
)

@Serializable
internal data class PantryScope(val pantryScope: String? = null)

@Serializable
internal data class CookingRequest(val recipeVersion: String, val pantryScope: String, val confirmationOf: String? = null)

@Serializable
internal data class CookingResult(
    val outcome: String,
    val actionId: String,
    val recipeId: String,
    val recipeVersion: String,
    val confirmationKey: String? = null,
    val totals: List<CookingTotal> = emptyList()
)

@Serializable
internal data class CookingTotal(val ingredientId: String, val unit: String, val deduct: String, val missing: String)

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
