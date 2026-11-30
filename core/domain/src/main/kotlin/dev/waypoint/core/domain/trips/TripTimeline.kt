package dev.waypoint.core.domain.trips

import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.Stay
import java.time.Instant

/** One row of a trip's itinerary, in the order you live it. */
sealed interface TimelineEntry {
    data class Leg(val flight: Flight) : TimelineEntry
    /** Time on the ground between legs that no stay explains (a connection, an airport change, an unbooked stay). */
    data class Ground(val gap: TripGap) : TimelineEntry
    data class Lodging(val stay: Stay) : TimelineEntry
    data class Booking(val plan: Plan) : TimelineEntry
}

/**
 * Interleaves flights, ground time and stays. A stay sorts by its check-in, but never before
 * the flight that lands on its check-in date (an evening arrival still lands before you check in).
 */
object TripTimeline {
    fun build(legs: List<Flight>, summary: TripSummary, stays: List<Stay>, plans: List<Plan> = emptyList()): List<TimelineEntry> {
        val gapsAfter = summary.gaps.associateBy { it.afterFlightId }
        fun legKey(f: Flight): Instant = f.live.departure.best ?: f.localDepartureDate.atStartOfDay(f.origin.timeZone).toInstant()
        fun stayKey(s: Stay): Instant {
            val landing = legs.filter { !it.live.isCancelled }
                .mapNotNull { f -> f.live.arrival.best?.takeIf { it.atZone(f.destination.timeZone).toLocalDate() == s.checkIn } }
                .maxOrNull()
            return if (landing != null && landing.isAfter(s.checkInAt)) landing.plusMillis(1) else s.checkInAt
        }
        val keyed = legs.map { legKey(it) to (TimelineEntry.Leg(it) as TimelineEntry) } +
            stays.map { stayKey(it) to TimelineEntry.Lodging(it) } +
            plans.map { it.startAt to TimelineEntry.Booking(it) }
        val out = mutableListOf<TimelineEntry>()
        for ((_, entry) in keyed.sortedWith(compareBy({ it.first }, { if (it.second is TimelineEntry.Leg) 0 else 1 }))) {
            out += entry
            if (entry is TimelineEntry.Leg) {
                gapsAfter[entry.flight.id]?.takeIf { !it.coveredByStay }?.let { out += TimelineEntry.Ground(it) }
            }
        }
        return out
    }
}
