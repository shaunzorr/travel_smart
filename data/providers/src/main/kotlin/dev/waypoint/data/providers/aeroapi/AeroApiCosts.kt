package dev.waypoint.data.providers.aeroapi

/**
 * AeroAPI v4 per-result-set fees (1 result set = up to 15 records; we always request one page).
 *
 * Checked against a real AeroAPI bill (Dec 2026): /flights/{ident} 653 calls = $3.26 ($0.005),
 * /schedules 669 calls = $13.38 ($0.02). History is still unverified. This is the single place
 * costs are defined; the budget maths follows automatically.
 */
object AeroApiCosts {
    const val FLIGHTS_BY_IDENT = 0.005
    const val SCHEDULES = 0.02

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
