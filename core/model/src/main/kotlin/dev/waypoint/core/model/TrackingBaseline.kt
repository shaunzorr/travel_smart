package dev.waypoint.core.model

import java.time.Instant

/**
 * The values the user was last told about. Delay events compare against this rather than
 * the previous snapshot, so a flight creeping 5 min per poll still fires once the
 * cumulative change crosses the threshold.
 */
data class TrackingBaseline(
    val departure: Instant? = null,
    val arrival: Instant? = null,
    val inboundProjectedDelayMinutes: Long? = null,
)
