package dev.waypoint.core.model

/** A lookup result the user can pick when adding a flight (one leg, possibly a codeshare). */
data class FlightCandidate(
    val providerId: String,
    val providerFlightId: String?,
    val ident: FlightIdent,
    val operatingIdent: String?,
    val codeshares: List<String>,
    val origin: AirportPoint,
    val destination: AirportPoint,
    val live: FlightLiveData,
    val scheduleOnly: Boolean,
)

data class FlightWithBooking(val flight: Flight, val booking: Booking?)
