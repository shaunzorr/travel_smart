package dev.waypoint.data.providers

import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData

/** A provider's flight, already normalised. [live] never carries the inbound (fetched separately). */
data class ProviderFlight(
    val providerId: String,
    val providerFlightId: String?,
    val ident: FlightIdent,
    val operatingIdent: String?,
    val codeshares: List<String>,
    val origin: AirportPoint,
    val destination: AirportPoint,
    val live: FlightLiveData,
    val inboundProviderFlightId: String?,
    /** True when only timetable data is known (no live status, gates, tail). */
    val scheduleOnly: Boolean,
)
