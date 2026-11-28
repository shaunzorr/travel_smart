package dev.waypoint.core.common.time

import java.time.Duration

/** Compact countdowns for cards and notifications. */
object Countdown {
    /**
     * "3d 4h", "2h 14m", "14m", "now". Seconds are dropped (rounded down) except when under a minute.
     */
    fun format(remaining: Duration): String {
        if (remaining.isNegative || remaining.isZero) return "now"
        val days = remaining.toDays()
        val hours = remaining.toHoursPart()
        val minutes = remaining.toMinutesPart()
        return when {
            days > 0 -> if (hours > 0) "${days}d ${hours}h" else "${days}d"
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "<1m"
        }
    }

    /** "1h 5m", "45m", "0m" for durations such as delays or flight time. */
    fun formatDuration(d: Duration): String {
        val abs = d.abs()
        val h = abs.toHours()
        val m = abs.toMinutesPart()
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }
}
