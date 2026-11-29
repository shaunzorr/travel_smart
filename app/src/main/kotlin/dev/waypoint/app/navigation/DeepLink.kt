package dev.waypoint.app.navigation

import android.content.Intent
import dev.waypoint.core.common.AppLinks

/** Where a notification or widget tap should land. */
sealed interface DeepLink {
    data class Flight(val id: Long) : DeepLink
    data class Trip(val id: Long) : DeepLink

    companion object {
        fun from(intent: Intent?): DeepLink? {
            intent ?: return null
            intent.getLongExtra(AppLinks.EXTRA_FLIGHT_ID, -1L).takeIf { it > 0 }?.let { return Flight(it) }
            intent.getLongExtra(AppLinks.EXTRA_TRIP_ID, -1L).takeIf { it > 0 }?.let { return Trip(it) }
            return null
        }
    }
}
