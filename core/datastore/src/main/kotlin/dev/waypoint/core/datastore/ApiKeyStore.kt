package dev.waypoint.core.datastore

import kotlinx.coroutines.flow.Flow

/** Provider API keys, encrypted at rest. The plain key only exists in memory while a request is built. */
interface ApiKeyStore {
    suspend fun get(provider: String): String?
    suspend fun set(provider: String, key: String)
    suspend fun clear(provider: String)
    fun observeHasKey(provider: String): Flow<Boolean>

    companion object {
        const val AEROAPI = "aeroapi"
        /** The user's own Claude API key, for booking import. */
        const val ANTHROPIC = "anthropic"
    }
}
