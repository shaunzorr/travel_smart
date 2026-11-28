package dev.waypoint.core.domain.diff

import java.util.Locale

data class DiffConfig(
    /** Minimum cumulative change in a departure/arrival estimate before DELAY/EARLY fires. */
    val delayThresholdMinutes: Long = 10,
    /** Minimum time the inbound aircraft needs on the ground before my departure. */
    val minTurnaroundMinutes: Long = 45,
    val use24HourClock: Boolean = false,
    val locale: Locale = Locale.ENGLISH,
)
