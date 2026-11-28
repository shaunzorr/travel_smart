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
    val displayCity: String get() = city ?: name ?: code
}
