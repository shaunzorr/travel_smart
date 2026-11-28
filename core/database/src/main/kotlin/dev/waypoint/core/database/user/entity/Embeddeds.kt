package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import dev.waypoint.core.model.FlightStatus
import java.time.Instant
import java.time.ZoneId

data class AirportPointEmbedded(
    val iata: String?,
    val icao: String?,
    val name: String?,
    val city: String?,
    @ColumnInfo(name = "time_zone") val timeZone: ZoneId,
)

/** Every column nullable so Room can map an absent inbound flight to null. */
data class InboundEmbedded(
    val ident: String?,
    @ColumnInfo(name = "provider_flight_id") val providerFlightId: String?,
    @ColumnInfo(name = "origin_code") val originCode: String?,
    @ColumnInfo(name = "origin_city") val originCity: String?,
    val status: FlightStatus?,
    @ColumnInfo(name = "dep_scheduled") val depScheduled: Instant?,
    @ColumnInfo(name = "dep_estimated") val depEstimated: Instant?,
    @ColumnInfo(name = "dep_actual") val depActual: Instant?,
    @ColumnInfo(name = "arr_scheduled") val arrScheduled: Instant?,
    @ColumnInfo(name = "arr_estimated") val arrEstimated: Instant?,
    @ColumnInfo(name = "arr_actual") val arrActual: Instant?,
)

/** Shared by flights (current state) and snapshots (history). */
data class LiveDataEmbedded(
    val status: FlightStatus,
    @ColumnInfo(name = "dep_scheduled") val depScheduled: Instant?,
    @ColumnInfo(name = "dep_estimated") val depEstimated: Instant?,
    @ColumnInfo(name = "dep_actual") val depActual: Instant?,
    @ColumnInfo(name = "arr_scheduled") val arrScheduled: Instant?,
    @ColumnInfo(name = "arr_estimated") val arrEstimated: Instant?,
    @ColumnInfo(name = "arr_actual") val arrActual: Instant?,
    @ColumnInfo(name = "actual_takeoff") val actualTakeoff: Instant?,
    @ColumnInfo(name = "actual_landing") val actualLanding: Instant?,
    @ColumnInfo(name = "dep_terminal") val depTerminal: String?,
    @ColumnInfo(name = "dep_gate") val depGate: String?,
    @ColumnInfo(name = "arr_terminal") val arrTerminal: String?,
    @ColumnInfo(name = "arr_gate") val arrGate: String?,
    @ColumnInfo(name = "baggage_belt") val baggageBelt: String?,
    @ColumnInfo(name = "aircraft_type") val aircraftType: String?,
    val registration: String?,
    @ColumnInfo(name = "diverted_to") val divertedTo: String?,
    @Embedded(prefix = "inbound_") val inbound: InboundEmbedded?,
)
