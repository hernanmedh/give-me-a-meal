package com.givemeameal.recipes

import kotlinx.serialization.Serializable

interface PendingCookingActionStore {
    fun load(endpoint: String, pantryScope: String): PendingCookingAction?
    fun save(endpoint: String, pantryScope: String, action: PendingCookingAction)
    fun clear(endpoint: String, pantryScope: String)
}

@Serializable
data class PendingCookingAction(
    val key: String,
    val recipeId: String,
    val recipeVersion: String,
    val confirmationOf: String? = null
)
