package dev.waypoint.feature.trips.components

import dev.waypoint.core.model.FlightWithBooking
import java.time.Instant

/** A flight that can be put in a trip; [currentTrip] is set when choosing it moves it from another trip. */
data class FlightChoice(val item: FlightWithBooking, val currentTrip: String?, val upcoming: Boolean) {
    val id: Long get() = item.flight.id
}

internal object FlightChoices {
    /** Upcoming flights soonest first, then past flights latest first; [excludeTrip]'s own legs left out. */
    fun build(all: List<FlightWithBooking>, tripNames: Map<Long, String>, now: Instant, excludeTrip: Long? = null): List<FlightChoice> {
        val choices = all.filter { excludeTrip == null || it.flight.tripId != excludeTrip }.map { fb ->
            val f = fb.flight
            val upcoming = !f.isHistorical && !f.isCompleted && (f.live.arrival.best?.isAfter(now) ?: true)
            FlightChoice(fb, f.tripId?.let(tripNames::get), upcoming)
        }
        fun start(c: FlightChoice) = c.item.flight.live.departure.best
            ?: c.item.flight.localDepartureDate.atStartOfDay(c.item.flight.origin.timeZone).toInstant()
        val (up, past) = choices.partition { it.upcoming }
        return up.sortedBy(::start) + past.sortedByDescending(::start)
    }
}
