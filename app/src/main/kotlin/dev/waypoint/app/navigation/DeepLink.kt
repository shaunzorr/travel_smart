package dev.waypoint.app.navigation

import android.content.Intent
import dev.waypoint.core.common.AppLinks

/** Where a notification or widget tap should land. */
sealed interface DeepLink {
    data class Flight(val id: Long) : DeepLink
    data class Trip(val id: Long) : DeepLink
    /** Something shared to Waypoint from another app: files and/or text. */
    data class Shared(val uris: List<String>, val text: String?) : DeepLink

    companion object {
        fun from(intent: Intent?): DeepLink? {
            intent ?: return null
            shared(intent)?.let { return it }
            intent.getLongExtra(AppLinks.EXTRA_FLIGHT_ID, -1L).takeIf { it > 0 }?.let { return Flight(it) }
            intent.getLongExtra(AppLinks.EXTRA_TRIP_ID, -1L).takeIf { it > 0 }?.let { return Trip(it) }
            return null
        }
    
        @Suppress("DEPRECATION")
        private fun shared(intent: Intent): Shared? {
            val uris = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM))
                Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM).orEmpty()
                else -> return null
            }
            val text = listOfNotNull(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
                .joinToString("\n\n").ifBlank { null }
            if (uris.isEmpty() && text == null) return null
            return Shared(uris.map { it.toString() }, text)
        }
    }
}
