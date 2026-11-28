package dev.waypoint.core.model

import java.time.ZoneId

data class Airport(
    val iata: String?,
    val icao: String?,
    val name: String,
    val city: String?,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timeZone: ZoneId,
) {
    val code: String get() = iata ?: icao ?: "???"

    fun toPoint() = AirportPoint(iata, icao, name, city, timeZone)
}

/**
 * @property layout seat groups across the cabin, e.g. "3-3" or "3-4-3" (typical economy).
 */
data class AircraftType(
    val icaoCode: String,
    val name: String,
    val manufacturer: String,
    val layout: String,
    val isWidebody: Boolean,
)
