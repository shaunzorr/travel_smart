package dev.waypoint.core.domain.home

import dev.waypoint.core.model.Flight
import java.time.Duration
import java.time.Instant

/** Which flights the home screen shows. Everything else lives in History (the logbook). */
data class HomeSplit<T>(
    /** Not yet arrived (including in the air and held at the gate). */
    val upcoming: List<T>,
    /** Landed, or cancelled, within the last [HomeSections.KEEP_AFTER_ARRIVAL]. */
    val recent: List<T>,
    /** Older: History only. Count shown as a link. */
    val pastCount: Int,
)

object HomeSections {
    /** A finished flight stays on the home screen this long after it lands (or was due to leave, if cancelled). */
    val KEEP_AFTER_ARRIVAL: Duration = Duration.ofHours(24)

    fun <T> split(items: List<T>, now: Instant, flight: (T) -> Flight): HomeSplit<T> {
        val tracked = items.filterNot { flight(it).isHistorical } // logged past flights never appear on home
        val upcoming = mutableListOf<T>()
        val recent = mutableListOf<T>()
        var past = 0
        for (item in tracked) {
            when (val end = finishedAt(flight(item), now)) {
                null -> upcoming += item
                else -> if (end.plus(KEEP_AFTER_ARRIVAL).isAfter(now)) recent += item else past++
            }
        }
        fun start(t: T) = flight(t).live.departure.best ?: flight(t).localDepartureDate.atStartOfDay(flight(t).origin.timeZone).toInstant()
        return HomeSplit(upcoming.sortedBy(::start), recent.sortedByDescending(::start), past + items.size - tracked.size)
    }

    /**
     * When the flight stopped being "upcoming", or null if it still is. Landed flights: the
     * arrival time. Cancelled: the scheduled departure. A flight with no data that's long past its
     * date counts as finished at the end of its departure day (+1 day for overnight arrivals).
     */
    fun finishedAt(f: Flight, now: Instant): Instant? {
        val live = f.live
        if (live.isCancelled) return (live.departure.scheduled ?: live.departure.best ?: dayEnd(f)).takeIf { !it.isAfter(now) }
        val arrival = live.arrival.best
        if (live.hasLanded || f.isCompleted) return arrival ?: now
        // No landing reported: past the expected arrival counts as arrived (tracking may have stopped).
        if (arrival != null) return arrival.takeIf { it.isBefore(now) }
        return dayEnd(f).takeIf { it.isBefore(now) }
    }

    private fun dayEnd(f: Flight): Instant = f.localDepartureDate.plusDays(2).atStartOfDay(f.origin.timeZone).toInstant()
}
