package com.givemeameal

import androidx.compose.ui.window.ComposeUIViewController
import com.givemeameal.network.PantrySession
import com.givemeameal.network.IosTokenStore
import com.givemeameal.network.SessionCredentials

fun MainViewController() = IosTokenStore().let { store ->
    val session = store.load()?.session()
    ComposeUIViewController { PantryApp(initialSession = session, onDisconnect = store::clear) }
}

fun AuthenticatedPantryViewController(endpoint: String, accessToken: String) = IosTokenStore().let { store ->
    val credentials = SessionCredentials(endpoint, accessToken)
    store.save(credentials)
    ComposeUIViewController { PantryApp(initialSession = credentials.session(), onDisconnect = store::clear) }
}
