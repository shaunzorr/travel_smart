package dev.waypoint.core.domain.trips

import dev.waypoint.core.domain.stats.StatsCalculator
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Flight
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class TripPhase { UPCOMING, IN_PROGRESS, COMPLETED, EMPTY }

/** What happens on the ground between two consecutive legs. */
enum class GapKind {
    /** Same airport, under [TripSummaries.CONNECTION_MAX]: a layover. */
    CONNECTION,
    /** Same airport, longer: you're staying somewhere. */
    STAY,
    /** Next leg leaves from a different airport (open jaw, train, drive). */
    OVERLAND,
}

data class TripGap(
    val afterFlightId: Long,
    val kind: GapKind,
    /** Where the previous leg landed. */
    val arrivedAt: AirportPoint,
    /** Where the next leg leaves from (same as [arrivedAt] unless [GapKind.OVERLAND]). */
    val departsFrom: AirportPoint,
    val duration: Duration?,
    /** Local nights between landing and the next departure (0 for same-day). */
    val nights: Int?,
)

data class TripSummary(
    val legs: Int,
    val cancelledLegs: Int,
    val distanceKm: Double,
    val airborne: Duration,
    /** True when any leg's airborne time was estimated from distance. */
    val airborneEstimated: Boolean,
    val start: LocalDate?,
    val end: LocalDate?,
    /** Calendar days, inclusive of both ends. */
    val days: Int?,
    val airportCodes: List<String>,
    val countryCodes: Set<String>,
    val phase: TripPhase,
    /** The next leg yet to depart, if the trip isn't over. */
    val nextLegId: Long?,
    val gaps: List<TripGap>,
) {
    val route: String get() = airportCodes.joinToString(" → ")
}

/**
 * Pure trip roll-up from its legs. Dates come from the legs, never stored; cancelled legs are
 * listed but don't count toward distance, time or the route.
 */
object TripSummaries {
    val CONNECTION_MAX: Duration = Duration.ofHours(24)

    fun of(legs: List<Flight>, airports: (String) -> Airport?, now: Instant = Instant.now()): TripSummary {
        val ordered = legs.sortedWith(compareBy({ it.live.departure.best ?: it.localDepartureDate.atStartOfDay(it.origin.timeZone).toInstant() }, { it.id }))
        val flown = ordered.filter { !it.live.isCancelled }
        if (flown.isEmpty()) {
            return TripSummary(legs.size, legs.size, 0.0, Duration.ZERO, false, null, null, null, emptyList(), emptySet(), TripPhase.EMPTY, null, emptyList())
        }

        var km = 0.0
        var airborne = Duration.ZERO
        var estimated = false
        for (f in flown) {
            km += StatsCalculator.distanceKm(f, airports) ?: 0.0
            val (d, est) = StatsCalculator.durationOf(f, airports)
            if (d != null) airborne = airborne.plus(d)
            estimated = estimated || est
        }

        val start = flown.first().localDepartureDate
        val last = flown.last()
        val end = last.live.arrival.best?.atZone(last.destination.timeZone)?.toLocalDate() ?: last.localDepartureDate

        return TripSummary(
            legs = ordered.size,
            cancelledLegs = ordered.size - flown.size,
            distanceKm = km,
            airborne = airborne,
            airborneEstimated = estimated,
            start = start,
            end = end,
            days = (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(1),
            airportCodes = route(flown),
            countryCodes = flown.flatMap { listOf(it.origin.code, it.destination.code) }.mapNotNull { airports(it)?.countryCode }.toSet(),
            phase = phase(flown, now),
            nextLegId = flown.firstOrNull { !departed(it, now) }?.id,
            gaps = flown.zipWithNext { a, b -> gap(a, b) },
        )
    }

    /** Airports in visiting order, collapsing a connection (A→B, B→C = A→B→C). */
    private fun route(flown: List<Flight>): List<String> {
        val out = mutableListOf<String>()
        for (f in flown) {
            if (out.lastOrNull() != f.origin.code) out += f.origin.code
            out += f.destination.code
        }
        return out
    }

    private fun departed(f: Flight, now: Instant): Boolean =
        f.isCompleted || f.live.hasDeparted || f.manualTakeoffAt != null || (f.live.departure.best?.isBefore(now) ?: f.isHistorical)

    private fun phase(flown: List<Flight>, now: Instant): TripPhase {
        val first = flown.first()
        val last = flown.last()
        val lastDone = last.isCompleted || last.live.hasLanded || (last.live.arrival.best?.isBefore(now) ?: last.isHistorical)
        return when {
            lastDone -> TripPhase.COMPLETED
            departed(first, now) -> TripPhase.IN_PROGRESS
            else -> TripPhase.UPCOMING
        }
    }

    private fun gap(a: Flight, b: Flight): TripGap {
        val landed = a.live.arrival.best
        val leaves = b.live.departure.best
        val duration = if (landed != null && leaves != null) Duration.between(landed, leaves) else null
        val same = sameAirport(a.destination, b.origin)
        val kind = when {
            !same -> GapKind.OVERLAND
            duration != null && duration < CONNECTION_MAX -> GapKind.CONNECTION
            else -> GapKind.STAY
        }
        val nights = if (landed != null && leaves != null) {
            val zone = a.destination.timeZone
            ChronoUnit.DAYS.between(landed.atZone(zone).toLocalDate(), leaves.atZone(zone).toLocalDate()).toInt().coerceAtLeast(0)
        } else {
            ChronoUnit.DAYS.between(a.localDepartureDate, b.localDepartureDate).toInt().coerceAtLeast(0)
        }
        return TripGap(a.id, kind, a.destination, b.origin, duration, nights)
    }

    private fun sameAirport(x: AirportPoint, y: AirportPoint): Boolean =
        (x.iata != null && x.iata == y.iata) || (x.icao != null && x.icao == y.icao)

    /** Suggested name from the legs: "Manila → Tokyo" or "Manila → Tokyo → Manila" collapses to "Tokyo". */
    fun suggestName(legs: List<Flight>): String {
        val flown = legs.filter { !it.live.isCancelled }.sortedBy { it.live.departure.best }
        if (flown.isEmpty()) return "Trip"
        val home = flown.first().origin
        val far = flown.map { it.destination }.lastOrNull { !sameAirport(it, home) } ?: flown.last().destination
        val roundTrip = sameAirport(flown.last().destination, home)
        return if (roundTrip) far.displayCity else "${home.displayCity} → ${flown.last().destination.displayCity}"
    }
}
