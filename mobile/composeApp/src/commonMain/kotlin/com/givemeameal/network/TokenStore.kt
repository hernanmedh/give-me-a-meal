package com.givemeameal.network

import kotlinx.serialization.Serializable

/** The authentication host supplies credentials; the pantry never implements login. */
interface TokenStore {
    fun load(): SessionCredentials?
    fun save(credentials: SessionCredentials)
    fun clear()
}

@Serializable
data class SessionCredentials(val endpoint: String, val accessToken: String) {
    fun session() = PantrySession(endpoint, accessToken)
    override fun toString() = "SessionCredentials([redacted])"
}
