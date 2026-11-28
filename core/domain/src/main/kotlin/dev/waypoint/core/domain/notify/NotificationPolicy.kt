package dev.waypoint.core.domain.notify

import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.QuietHours
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

enum class Delivery { ALERT, SILENT }

object NotificationPolicy {

    /** Gate changes break quiet hours only this close to departure. */
    val URGENT_GATE_WINDOW: Duration = Duration.ofHours(4)

    fun delivery(
        type: FlightEventType,
        now: Instant,
        userZone: ZoneId,
        quiet: QuietHours,
        expectedDeparture: Instant?,
    ): Delivery {
        if (!quiet.enabled || !isQuiet(now.atZone(userZone).toLocalTime(), quiet)) return Delivery.ALERT
        if (type == FlightEventType.CANCELLED) return Delivery.ALERT
        if (type == FlightEventType.GATE_CHANGE && expectedDeparture != null) {
            val until = Duration.between(now, expectedDeparture)
            if (!until.isNegative && until <= URGENT_GATE_WINDOW) return Delivery.ALERT
        }
        return Delivery.SILENT
    }

    /** Handles windows that wrap midnight (22:00 → 07:00). Start inclusive, end exclusive. */
    fun isQuiet(t: LocalTime, q: QuietHours): Boolean = when {
        q.start == q.end -> false
        q.start.isBefore(q.end) -> !t.isBefore(q.start) && t.isBefore(q.end)
        else -> !t.isBefore(q.start) || t.isBefore(q.end)
    }
}
