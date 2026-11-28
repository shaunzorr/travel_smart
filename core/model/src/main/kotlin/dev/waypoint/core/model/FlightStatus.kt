package dev.waypoint.core.model

/** Normalised flight state, independent of any provider's wording. */
enum class FlightStatus {
    SCHEDULED,
    DELAYED,
    BOARDING,
    DEPARTED,
    EN_ROUTE,
    LANDED,
    ARRIVED,
    CANCELLED,
    DIVERTED,
    UNKNOWN,
    ;

    val isTerminal: Boolean get() = this == ARRIVED || this == CANCELLED
    val isAirborneOrLater: Boolean get() = this in setOf(DEPARTED, EN_ROUTE, LANDED, ARRIVED, DIVERTED)
}
