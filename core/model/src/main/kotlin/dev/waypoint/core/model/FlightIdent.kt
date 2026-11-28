package dev.waypoint.core.model

/**
 * A flight designator such as QF71 / QFA71.
 * [airlineIata] or [airlineIcao] is set (usually both once resolved).
 */
data class FlightIdent(
    val airlineIata: String?,
    val airlineIcao: String?,
    val number: String,
) {
    init {
        require(airlineIata != null || airlineIcao != null) { "An airline code is required" }
        require(number.isNotBlank()) { "A flight number is required" }
    }

    /** Human display form, IATA preferred: "QF71". */
    val display: String get() = (airlineIata ?: airlineIcao) + number

    /** Form most providers accept, ICAO preferred: "QFA71". */
    val providerQuery: String get() = (airlineIcao ?: airlineIata) + number
}
