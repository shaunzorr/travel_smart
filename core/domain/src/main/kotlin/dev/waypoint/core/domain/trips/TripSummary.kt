package dev.waypoint.core.domain.trips

import dev.waypoint.core.domain.stats.StatsCalculator
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.Stay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** [PLANNING]: nothing dated yet. [EMPTY]: only cancelled legs. */
enum class TripPhase { PLANNING, UPCOMING, IN_PROGRESS, COMPLETED, EMPTY }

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
    /** Stays that overlap this time on the ground (empty for a connection). */
    val stayIds: List<Long> = emptyList(),
) {
    /** A stay accounts for this gap, so "7 nights in Tokyo" would only repeat it. */
    val coveredByStay: Boolean get() = stayIds.isNotEmpty() && kind == GapKind.STAY
}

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
    val stays: Int = 0,
    val stayNights: Int = 0,
    val plans: Int = 0,
) {
    val route: String get() = airportCodes.joinToString(" → ")
}

/**
 * Pure trip roll-up from its legs. Dates come from the legs, never stored; cancelled legs are
 * listed but don't count toward distance, time or the route.
 */
object TripSummaries {
    val CONNECTION_MAX: Duration = Duration.ofHours(24)

    fun of(
        legs: List<Flight>,
        airports: (String) -> Airport?,
        now: Instant = Instant.now(),
        stays: List<Stay> = emptyList(),
        plans: List<Plan> = emptyList(),
    ): TripSummary {
        val ordered = legs.sortedWith(compareBy({ it.live.departure.best ?: it.localDepartureDate.atStartOfDay(it.origin.timeZone).toInstant() }, { it.id }))
        val flown = ordered.filter { !it.live.isCancelled }
        val sortedStays = stays.sortedBy { it.checkInAt }
        if (flown.isEmpty() && sortedStays.isEmpty() && plans.isEmpty()) {
            val phase = if (legs.isEmpty()) TripPhase.PLANNING else TripPhase.EMPTY
            return TripSummary(legs.size, legs.size, 0.0, Duration.ZERO, false, null, null, null, emptyList(), emptySet(), phase, null, emptyList())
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

        val last = flown.lastOrNull()
        val flightStart = flown.firstOrNull()?.localDepartureDate
        val flightEnd = last?.let { it.live.arrival.best?.atZone(it.destination.timeZone)?.toLocalDate() ?: it.localDepartureDate }
        val start = listOfNotNull(flightStart, sortedStays.firstOrNull()?.checkIn, plans.minOfOrNull { it.startDate }).min()
        val end = listOfNotNull(flightEnd, sortedStays.maxOfOrNull { it.checkOut }, plans.maxOfOrNull { it.lastDate }).max()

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
            phase = phase(flown, sortedStays, plans, now),
            nextLegId = flown.firstOrNull { !departed(it, now) }?.id,
            gaps = flown.zipWithNext { a, b -> gap(a, b, sortedStays) },
            stays = sortedStays.size,
            stayNights = sortedStays.sumOf { it.nights },
            plans = plans.size,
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

    private fun phase(flown: List<Flight>, stays: List<Stay>, plans: List<Plan>, now: Instant): TripPhase {
        val last = flown.lastOrNull()
        val flightsDone = last == null || last.isCompleted || last.live.hasLanded || (last.live.arrival.best?.isBefore(now) ?: last.isHistorical)
        val staysDone = stays.all { it.checkOutAt.isBefore(now) }
        val plansDone = plans.all { (it.endAt ?: it.startAt).isBefore(now) }
        val started = flown.any { departed(it, now) } || stays.any { !it.checkInAt.isAfter(now) } || plans.any { !it.startAt.isAfter(now) }
        return when {
            flightsDone && staysDone && plansDone -> TripPhase.COMPLETED
            started -> TripPhase.IN_PROGRESS
            else -> TripPhase.UPCOMING
        }
    }

    private fun gap(a: Flight, b: Flight, stays: List<Stay>): TripGap {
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
        // Local dates on the ground; a stay counts if any of its nights fall inside them.
        val from = landed?.atZone(a.destination.timeZone)?.toLocalDate() ?: a.localDepartureDate
        val to = leaves?.atZone(b.origin.timeZone)?.toLocalDate() ?: b.localDepartureDate
        val overlapping = if (kind == GapKind.CONNECTION) emptyList() else stays.filter { it.checkIn < to && it.checkOut > from }.map { it.id }
        return TripGap(a.id, kind, a.destination, b.origin, duration, nights, overlapping)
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
