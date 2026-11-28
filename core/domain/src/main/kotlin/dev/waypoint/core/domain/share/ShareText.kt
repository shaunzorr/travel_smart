package dev.waypoint.core.domain.share

import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.model.Flight

/**
 * One-tap status text for the share sheet, e.g.
 * "QF71 delayed 35m · now departs 7:15 PM Perth time from gate 12, Terminal 1. Lands 1:05 AM in Manila."
 * Always airport-local times with the city named, because the recipient may be anywhere.
 */
object ShareText {
    private const val ON_TIME_MINUTES = 5L

    fun build(f: Flight, use24Hour: Boolean): String {
        val t = TimeFormats(use24Hour)
        val l = f.live
        val label = f.label
        val from = f.origin.displayCity
        val to = f.destination.displayCity
        val route = "$label ${f.origin.code}→${f.destination.code}"
        val dep = l.departure.best
        val arr = l.arrival.best
        val arrText = arr?.let { "${t.clock(it, f.destination.timeZone)} in $to" }

        return when {
            l.isCancelled -> "$route has been cancelled."
            l.isDiverted -> "$route has been diverted" + (l.divertedTo?.let { " to $it" } ?: "") + "."
            l.hasLanded -> buildString {
                append("$label landed in $to")
                (l.arrival.actual ?: l.actualLanding)?.let { append(" at ${t.clock(it, f.destination.timeZone)}") }
                lateness(l.arrival.delay?.toMinutes())?.let { append(" ($it)") }
                l.arrivalTerminal?.let { append(", Terminal $it") }
                l.baggageBelt?.let { append(", bags on belt $it") }
                append(".")
            }
            l.hasDeparted -> buildString {
                append("$label is in the air from $from")
                arrText?.let { append(", landing $it") }
                lateness(l.arrival.delay?.toMinutes())?.let { append(" ($it)") }
                l.arrivalTerminal?.let { append(", Terminal $it") }
                append(".")
            }
            else -> buildString {
                val delay = l.departure.delay?.toMinutes() ?: 0
                append(label)
                if (delay >= ON_TIME_MINUTES) append(" delayed ${Countdown.formatDuration(java.time.Duration.ofMinutes(delay))} ·")
                else append(" on time ·")
                dep?.let { append(" departs ${t.clock(it, f.origin.timeZone)} $from time") }
                l.departureGate?.let { append(" from gate $it") }
                l.departureTerminal?.let { append(if (l.departureGate != null) ", Terminal $it" else " from Terminal $it") }
                append(".")
                arrText?.let { append(" Lands $it") }
                if (arrText != null) {
                    lateness(l.arrival.delay?.toMinutes())?.takeIf { delay < ON_TIME_MINUTES && it != "on time" }?.let { append(" ($it)") }
                    append(".")
                }
            }
        }
    }

    private fun lateness(min: Long?): String? = when {
        min == null -> null
        min >= ON_TIME_MINUTES -> "${Countdown.formatDuration(java.time.Duration.ofMinutes(min))} late"
        min <= -ON_TIME_MINUTES -> "${Countdown.formatDuration(java.time.Duration.ofMinutes(-min))} early"
        else -> "on time"
    }
}
