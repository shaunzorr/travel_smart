package dev.waypoint.core.model

import java.time.ZoneId

/** An airport as referenced by a flight: codes, display names and its IANA zone. */
data class AirportPoint(
    val iata: String?,
    val icao: String?,
    val name: String?,
    val city: String?,
    val timeZone: ZoneId,
) {
    val code: String get() = iata ?: icao ?: "???"
    /** Short city for display: "Manila (Pasay)" → "Manila", "Cebu City/Lapu-Lapu City" → "Cebu City". */
    val displayCity: String get() = cleanCity(city) ?: name ?: code

    companion object {
        fun cleanCity(raw: String?): String? =
            raw?.substringBefore('(')?.substringBefore('/')?.substringBefore(',')?.trim()?.removePrefix("Metro ")?.ifEmpty { null }
    }
}
