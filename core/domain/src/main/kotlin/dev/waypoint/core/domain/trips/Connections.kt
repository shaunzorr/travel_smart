package dev.waypoint.core.domain.trips

import dev.waypoint.core.model.Flight
import java.time.Duration

/** A layover between two consecutive legs at the same airport. */
data class Connection(
    val inbound: Flight,
    val outbound: Flight,
    /** Expected arrival of [inbound] → expected departure of [outbound]. Negative = already missed. */
    val time: Duration,
) {
    val airportCode: String get() = inbound.destination.code
    fun isTight(threshold: Duration): Boolean = time < threshold
    val isMissed: Boolean get() = time.isNegative
}

/**
 * Connections are inferred, not declared: leg B departs from where leg A arrived within
 * [MAX_LAYOVER]. Works with or without trips, so a missed-connection warning never depends on
 * the user having grouped flights.
 */
object Connections {
    val MAX_LAYOVER: Duration = Duration.ofHours(24)
    val DEFAULT_TIGHT: Duration = Duration.ofMinutes(60)

    fun find(flights: List<Flight>): List<Connection> {
        val legs = flights.filter { !it.live.isCancelled && it.live.departure.best != null && it.live.arrival.best != null }
            .sortedBy { it.live.departure.best }
        return legs.zipWithNext().mapNotNull { (a, b) ->
            if (!sameAirport(a, b)) return@mapNotNull null
            val gap = Duration.between(a.live.arrival.best, b.live.departure.best)
            if (gap > MAX_LAYOVER) null else Connection(a, b, gap)
        }
    }

    /** The connection [flight] feeds into or departs from, if any. */
    fun forFlight(flightId: Long, flights: List<Flight>): List<Connection> =
        find(flights).filter { it.inbound.id == flightId || it.outbound.id == flightId }

    /** True when a change moved a connection from comfortable to tight (or missed): notify once. */
    fun becameTight(before: Duration?, after: Duration, threshold: Duration): Boolean =
        after < threshold && (before == null || before >= threshold)

    private fun sameAirport(a: Flight, b: Flight): Boolean {
        val x = a.destination
        val y = b.origin
        return (x.iata != null && x.iata == y.iata) || (x.icao != null && x.icao == y.icao)
    }
}

/** Multi-stop flights: legs of one flight number that chain airport to airport. */
object LegChains {
    /** Orders [legs] into a single chain (A→B, B→C, …) or returns null if they don't form one. */
    fun <T> chain(legs: List<T>, from: (T) -> String, to: (T) -> String): List<T>? {
        if (legs.size < 2) return null
        val start = legs.firstOrNull { l -> legs.none { to(it) == from(l) } } ?: return null
        val ordered = mutableListOf(start)
        while (ordered.size < legs.size) {
            val next = legs.firstOrNull { it !in ordered && from(it) == to(ordered.last()) } ?: return null
            ordered += next
        }
        return ordered
    }

    fun <T> tripName(ordered: List<T>, label: String, from: (T) -> String, to: (T) -> String): String =
        "$label ${from(ordered.first())} → ${to(ordered.last())}"
}
