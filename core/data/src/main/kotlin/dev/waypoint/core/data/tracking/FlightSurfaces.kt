package dev.waypoint.core.data.tracking

/**
 * Out-of-app surfaces showing flight state (home-screen widget). Tracking calls [refresh] after
 * each re-plan; the widget module provides the implementation, so tracking never depends on it.
 */
fun interface FlightSurfaces {
    suspend fun refresh()
}
