package dev.waypoint.core.domain.ident

import dev.waypoint.core.model.FlightIdent

/**
 * Parses user-typed flight numbers: "QF71", "qf 71", "QFA71", "PR 0218", "5J891", "U2 8215".
 *
 * IATA airline designators are 2 characters (letters or one digit + letter, e.g. 5J, U2, 3K);
 * ICAO designators are 3 letters. Flight numbers are 1–4 digits with an optional suffix letter.
 * Leading zeros are dropped ("PR0218" → "PR218") because providers index without them.
 */
object FlightIdentParser {

    private val pattern = Regex("""^([A-Z]{3}|[A-Z0-9]{2})\s*-?\s*(\d{1,4})([A-Z]?)$""")

    fun parse(input: String): FlightIdent? {
        val cleaned = input.trim().uppercase().replace(Regex("""\s+"""), " ")
        val m = pattern.matchEntire(cleaned) ?: return null
        val (airline, digits, suffix) = m.destructured
        // A 2-char code made only of digits (e.g. "12") isn't an airline.
        if (airline.all { it.isDigit() }) return null
        val number = digits.trimStart('0').ifEmpty { "0" } + suffix
        return if (airline.length == 3) {
            FlightIdent(airlineIata = null, airlineIcao = airline, number = number)
        } else {
            FlightIdent(airlineIata = airline, airlineIcao = null, number = number)
        }
    }
}
