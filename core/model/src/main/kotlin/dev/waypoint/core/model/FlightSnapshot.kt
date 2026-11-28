package dev.waypoint.core.model

import java.time.Instant
import java.time.ZoneId

/** Normalised result of one poll, kept as history and fed to the diff engine. */
data class FlightSnapshot(
    val id: Long = 0,
    val flightId: Long,
    val polledAt: Instant,
    val providerId: String,
    val data: FlightLiveData,
    /** Context needed to phrase event messages in airport-local time. */
    val flightLabel: String,
    val originZone: ZoneId,
    val destinationZone: ZoneId,
)
