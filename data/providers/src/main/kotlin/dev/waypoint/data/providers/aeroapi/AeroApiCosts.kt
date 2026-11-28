package dev.waypoint.data.providers.aeroapi

/**
 * AeroAPI v4 per-result-set fees (1 result set = up to 15 records; we always request one page).
 *
 * UNVERIFIED: these figures are from FlightAware's published fee table as remembered at
 * build time; the docs host was not reachable from the build environment. Check
 * https://www.flightaware.com/aeroapi/portal/resources and update here — this is the single
 * place costs are defined, and the budget maths follows automatically.
 */
object AeroApiCosts {
    const val FLIGHTS_BY_IDENT = 0.005
    const val SCHEDULES = 0.005

    /** Historical flights (> 10 days ago). Noticeably pricier than live lookups — UNVERIFIED as above. */
    const val HISTORY = 0.025

    fun forEndpoint(endpoint: AeroApiEndpoint): Double = when (endpoint) {
        AeroApiEndpoint.FLIGHTS_IDENT, AeroApiEndpoint.FLIGHTS_FA_ID -> FLIGHTS_BY_IDENT
        AeroApiEndpoint.SCHEDULES -> SCHEDULES
        AeroApiEndpoint.HISTORY -> HISTORY
    }
}

enum class AeroApiEndpoint(val label: String) {
    FLIGHTS_IDENT("GET /flights/{ident}"),
    FLIGHTS_FA_ID("GET /flights/{fa_flight_id}"),
    SCHEDULES("GET /schedules/{start}/{end}"),
    HISTORY("GET /history/flights/{ident}"),
}
