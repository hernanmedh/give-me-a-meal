package com.givemeameal

import androidx.compose.ui.window.ComposeUIViewController
import com.givemeameal.network.PantrySession
import com.givemeameal.network.IosTokenStore
import com.givemeameal.network.SessionCredentials
import com.givemeameal.recipes.IosPendingCookingActionStore

fun MainViewController() = IosTokenStore().let { store ->
    val session = store.load()?.session()
    val cooking = IosPendingCookingActionStore()
    ComposeUIViewController { PantryApp(initialSession = session, cookingStore = cooking, onDisconnect = store::clear) }
}

fun AuthenticatedPantryViewController(endpoint: String, accessToken: String) = IosTokenStore().let { store ->
    val credentials = SessionCredentials(endpoint, accessToken)
    store.save(credentials)
    val cooking = IosPendingCookingActionStore()
    ComposeUIViewController {
        PantryApp(initialSession = credentials.session(), cookingStore = cooking, onDisconnect = store::clear)
    }
}
