package dev.waypoint.core.model

import java.time.Duration
import java.time.Instant

/** Scheduled / estimated / actual instants (UTC) for one end of a flight. */
data class EventTimes(
    val scheduled: Instant?,
    val estimated: Instant? = null,
    val actual: Instant? = null,
) {
    /** Best current knowledge: actual, else estimate, else schedule. */
    val best: Instant? get() = actual ?: estimated ?: scheduled

    /** Positive when late against schedule, null if unknown. */
    val delay: Duration? get() {
        val s = scheduled ?: return null
        val b = best ?: return null
        return Duration.between(s, b)
    }

    companion object {
        val EMPTY = EventTimes(null)
    }
}
