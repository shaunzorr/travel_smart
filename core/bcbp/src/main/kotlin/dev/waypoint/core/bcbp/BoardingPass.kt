package dev.waypoint.core.bcbp

import java.time.LocalDate

/**
 * A decoded IATA Bar Coded Boarding Pass (Resolution 792). The passenger name is parsed but
 * deliberately not exposed: Waypoint has no reason to store it.
 */
data class BoardingPass(
    val legs: List<BoardingPassLeg>,
    val electronicTicket: Boolean,
    /** Date the pass was issued, when the airline encoded it (used to resolve the flight year). */
    val issueDate: LocalDate?,
)

data class BoardingPassLeg(
    val bookingReference: String,
    val from: String,
    val to: String,
    /** Operating carrier as printed, e.g. "PR". */
    val carrier: String,
    /** Without leading zeros, suffix letter kept: "218", "123A". */
    val flightNumber: String,
    /** Day-of-year from the barcode (1–366). */
    val julianDay: Int,
    /** Resolved calendar date (see [JulianDates]). */
    val date: LocalDate,
    /** IATA compartment / booking class letter, e.g. "Y", "J". */
    val compartment: Char,
    val cabin: Cabin,
    /** "23A", or null for unassigned ("INF", "GATE", blanks). */
    val seat: String?,
    val checkInSequence: String?,
    val marketingCarrier: String?,
) {
    val flightDesignator: String get() = carrier + flightNumber
}

enum class Cabin { FIRST, BUSINESS, PREMIUM_ECONOMY, ECONOMY }
