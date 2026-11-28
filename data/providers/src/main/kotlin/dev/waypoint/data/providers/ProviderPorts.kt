package dev.waypoint.data.providers

import dev.waypoint.core.model.ApiCallLog
import dev.waypoint.core.model.AirportPoint

/** Persists every outbound API call for the cost log. Implemented by the data layer. */
fun interface ApiUsageRecorder {
    suspend fun record(log: ApiCallLog)
}

/** Resolves airport codes to points with IANA zones from bundled reference data. */
fun interface AirportDirectory {
    suspend fun point(code: String): AirportPoint?
}

/** Supplies the provider's API key at call time (never cached in the provider). */
fun interface ApiKeyProvider {
    suspend fun key(): String?
}
