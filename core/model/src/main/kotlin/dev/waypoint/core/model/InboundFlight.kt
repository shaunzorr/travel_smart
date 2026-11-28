package dev.waypoint.core.model

import java.time.Instant

/** The previous leg flown by the aircraft operating my flight. */
data class InboundFlight(
    val ident: String,
    val providerFlightId: String?,
    val originCode: String?,
    val originCity: String?,
    val status: FlightStatus,
    val departure: EventTimes,
    val arrival: EventTimes,
) {
    val hasDeparted: Boolean get() = departure.actual != null || status.isAirborneOrLater
    val hasLanded: Boolean get() = arrival.actual != null || status == FlightStatus.LANDED || status == FlightStatus.ARRIVED
}
