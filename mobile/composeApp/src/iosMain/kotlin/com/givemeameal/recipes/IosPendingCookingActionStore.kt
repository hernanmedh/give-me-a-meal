package com.givemeameal.recipes

import com.givemeameal.network.DeviceKeychainItem
import kotlinx.serialization.json.Json

internal class IosPendingCookingActionStore : PendingCookingActionStore {
    override fun load(endpoint: String, pantryScope: String): PendingCookingAction? =
        item(endpoint, pantryScope).load()?.let { Json.decodeFromString(it) }

    override fun save(endpoint: String, pantryScope: String, action: PendingCookingAction) =
        item(endpoint, pantryScope).save(Json.encodeToString(action))

    override fun clear(endpoint: String, pantryScope: String) = item(endpoint, pantryScope).clear()

    private fun item(endpoint: String, pantryScope: String) =
        DeviceKeychainItem("cooking.v1|$endpoint|$pantryScope")
}
