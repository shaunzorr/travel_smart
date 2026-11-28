package dev.waypoint.core.model

import java.time.Instant

/**
 * The changeable, provider-reported part of a flight. Shared by [Flight] (current state)
 * and [FlightSnapshot] (history) so the diff engine works on one shape.
 */
data class FlightLiveData(
    val status: FlightStatus,
    val departure: EventTimes,
    val arrival: EventTimes,
    val actualTakeoff: Instant? = null,
    val actualLanding: Instant? = null,
    val departureTerminal: String? = null,
    val departureGate: String? = null,
    val arrivalTerminal: String? = null,
    val arrivalGate: String? = null,
    val baggageBelt: String? = null,
    val aircraftType: String? = null,
    val registration: String? = null,
    val divertedTo: String? = null,
    val inbound: InboundFlight? = null,
) {
    val isCancelled: Boolean get() = status == FlightStatus.CANCELLED
    val isDiverted: Boolean get() = status == FlightStatus.DIVERTED || divertedTo != null
    val hasDeparted: Boolean get() = departure.actual != null || actualTakeoff != null || status.isAirborneOrLater
    val hasLanded: Boolean get() = actualLanding != null || arrival.actual != null ||
        status == FlightStatus.LANDED || status == FlightStatus.ARRIVED
}
