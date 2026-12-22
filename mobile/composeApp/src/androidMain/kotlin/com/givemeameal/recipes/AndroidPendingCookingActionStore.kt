package com.givemeameal.recipes

import android.content.Context
import kotlinx.serialization.json.Json

internal class AndroidPendingCookingActionStore(context: Context) : PendingCookingActionStore {
    private val preferences = context.getSharedPreferences("pending-cooking.v1", Context.MODE_PRIVATE)

    override fun load(endpoint: String, pantryScope: String): PendingCookingAction? =
        preferences.getString(key(endpoint, pantryScope), null)?.let { Json.decodeFromString(it) }

    override fun save(endpoint: String, pantryScope: String, action: PendingCookingAction) {
        check(preferences.edit().putString(key(endpoint, pantryScope), Json.encodeToString(action)).commit())
    }

    override fun clear(endpoint: String, pantryScope: String) {
        check(preferences.edit().remove(key(endpoint, pantryScope)).commit())
    }

    private fun key(endpoint: String, pantryScope: String) = "$endpoint|$pantryScope"
}
