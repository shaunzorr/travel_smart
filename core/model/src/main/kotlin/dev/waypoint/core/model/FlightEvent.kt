package dev.waypoint.core.model

import java.time.Instant

enum class FlightEventType {
    DELAY,
    EARLY,
    /** Departs on time but the arrival estimate moved later (e.g. longer routing, headwinds). */
    ARRIVAL_DELAY,
    GATE_ASSIGNED,
    GATE_CHANGE,
    TERMINAL_CHANGE,
    CANCELLED,
    DIVERTED,
    BOARDING,
    DEPARTED,
    LANDED,
    BAGGAGE_BELT,
    AIRCRAFT_SWAP,
    INBOUND_DELAYED,
    INBOUND_DEPARTED,
    INBOUND_LANDED,
}

data class FlightEvent(
    val id: Long = 0,
    val flightId: Long,
    val type: FlightEventType,
    val occurredAt: Instant,
    val oldValue: String?,
    val newValue: String?,
    val message: String,
    val notified: Boolean = false,
)
