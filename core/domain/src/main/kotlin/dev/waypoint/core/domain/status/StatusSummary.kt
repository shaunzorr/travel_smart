package dev.waypoint.core.domain.status

import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import java.time.Duration

/** Short, colour-codable status shared by cards, notifications and share text. */
enum class StatusTone { NEUTRAL, ON_TIME, ARRIVING_LATE, MINOR_DELAY, MAJOR_DELAY, CANCELLED, IN_AIR, DONE }

data class StatusSummary(val label: String, val tone: StatusTone)

object StatusSummaries {
    /** 15 min is the industry on-time definition (also used for stats). */
    private val ON_TIME = Duration.ofMinutes(15)
    private val MAJOR = Duration.ofMinutes(45)

    fun of(live: FlightLiveData): StatusSummary {
        return when {
            live.isCancelled -> StatusSummary("Cancelled", StatusTone.CANCELLED)
            live.isDiverted -> StatusSummary("Diverted" + (live.divertedTo?.let { " to $it" } ?: ""), StatusTone.CANCELLED)
            live.status == FlightStatus.ARRIVED || live.hasLanded -> {
                val d = live.arrival.delay
                val tail = if (d != null && d > ON_TIME) " · ${Countdown.formatDuration(d)} late" else ""
                StatusSummary("Landed$tail", StatusTone.DONE)
            }
            live.hasDeparted -> {
                val d = live.arrival.delay
                when {
                    d != null && d > ON_TIME -> StatusSummary("In the air · ${Countdown.formatDuration(d)} late", StatusTone.IN_AIR)
                    else -> StatusSummary("In the air", StatusTone.IN_AIR)
                }
            }
            live.status == FlightStatus.BOARDING -> StatusSummary("Boarding", StatusTone.ON_TIME)
            else -> {
                val d = live.departure.delay
                val a = live.arrival.delay
                when {
                    // On-time departure, late landing: you still need to be at the gate on time.
                    (d == null || d < Duration.ofMinutes(5)) && a != null && a > ON_TIME ->
                        StatusSummary("Lands ${Countdown.formatDuration(a)} late", StatusTone.ARRIVING_LATE)
                    d == null -> StatusSummary("Scheduled", StatusTone.NEUTRAL)
                    d >= MAJOR -> StatusSummary("Delayed ${Countdown.formatDuration(d)}", StatusTone.MAJOR_DELAY)
                    d >= Duration.ofMinutes(5) -> StatusSummary("Delayed ${Countdown.formatDuration(d)}", StatusTone.MINOR_DELAY)
                    d <= Duration.ofMinutes(-5) -> StatusSummary("Early ${Countdown.formatDuration(d)}", StatusTone.ON_TIME)
                    else -> StatusSummary("On time", StatusTone.ON_TIME)
                }
            }
        }
    }
}
