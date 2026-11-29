package dev.waypoint.core.domain.trips

import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.Stay
import java.time.LocalDate
import java.time.ZoneId

/** Where a stay could be: one place on the trip with its time zone (for the stay form's picker). */
data class StayPlace(val city: String, val zone: ZoneId)

data class StayDraftDefaults(val checkIn: LocalDate, val checkOut: LocalDate, val place: StayPlace?)

/** Pre-fills a new stay from what the trip already knows, so most stays need only a name. */
object StaySuggestions {
    /** Trip cities in visiting order, one per city. */
    fun places(legs: List<Flight>): List<StayPlace> = legs.filter { !it.live.isCancelled }
        .sortedBy { it.live.departure.best }
        .flatMap { listOf(it.origin, it.destination) }
        .map { StayPlace(it.displayCity, it.timeZone) }
        .distinctBy { it.city }

    /**
     * First nights on the ground that no stay covers yet (landing date → next departure date, in
     * that city); else the night after the last stay; else the trip's first arrival; else [today].
     */
    fun defaults(legs: List<Flight>, summary: TripSummary, stays: List<Stay>, today: LocalDate): StayDraftDefaults {
        val byId = legs.associateBy { it.id }
        summary.gaps.firstOrNull { it.kind != GapKind.CONNECTION && it.stayIds.isEmpty() && (it.nights ?: 0) > 0 }?.let { g ->
            val inbound = byId[g.afterFlightId]
            val from = inbound?.live?.arrival?.best?.atZone(g.arrivedAt.timeZone)?.toLocalDate() ?: inbound?.localDepartureDate
            if (from != null) {
                return StayDraftDefaults(from, from.plusDays((g.nights ?: 1).toLong().coerceAtLeast(1)), StayPlace(g.arrivedAt.displayCity, g.arrivedAt.timeZone))
            }
        }
        stays.maxByOrNull { it.checkOut }?.let { last ->
            val place = places(legs).firstOrNull { it.zone == last.timeZone } ?: StayPlace(last.name, last.timeZone)
            return StayDraftDefaults(last.checkOut, last.checkOut.plusDays(1), place)
        }
        legs.filter { !it.live.isCancelled }.minByOrNull { it.live.departure.best ?: it.createdAt }?.let { first ->
            val arrive = first.live.arrival.best?.atZone(first.destination.timeZone)?.toLocalDate() ?: first.localDepartureDate
            return StayDraftDefaults(arrive, arrive.plusDays(1), StayPlace(first.destination.displayCity, first.destination.timeZone))
        }
        return StayDraftDefaults(today, today.plusDays(1), null)
    }
}
