package com.givemeameal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.givemeameal.network.AndroidTokenStore
import com.givemeameal.network.PantrySession
import com.givemeameal.recipes.AndroidPendingCookingActionStore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tokens = AndroidTokenStore(this)
        val cooking = AndroidPendingCookingActionStore(this)
        val allowDemo = resources.getBoolean(R.bool.pantry_developer_connection)
        val demoToken = resources.getString(R.string.pantry_demo_access_token)
        val session = tokens.load()?.session() ?: if (allowDemo && demoToken.isNotBlank()) {
            PantrySession("http://10.0.2.2:8080", demoToken, allowEmulatorHttp = true)
        } else null
        setContent { PantryApp(initialSession = session,
            allowDeveloperConnection = allowDemo,
            cookingStore = cooking, onDisconnect = tokens::clear) }
    }
}
