package dev.waypoint.core.domain.reminders

import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings
import dev.waypoint.core.model.Stay
import java.time.Duration
import java.time.Instant

enum class StayReminderType(val kind: NotificationKind) {
    CHECK_IN(NotificationKind.STAY_CHECK_IN),
    CHECK_OUT(NotificationKind.STAY_CHECK_OUT),
}

data class StayReminder(val stayId: Long, val tripId: Long, val type: StayReminderType, val at: Instant, val title: String, val text: String)

/**
 * Check-in and check-out nudges from the times on the booking. Check-in fires at the booked
 * time (what you can act on: the room is ready). Check-out fires [CHECK_OUT_LEAD] before the
 * deadline: a reminder at the deadline itself is too late to pack. Without a booked time the
 * typical 15:00 / 11:00 is used and the text says so.
 */
object StayReminderPlanner {
    val CHECK_OUT_LEAD: Duration = Duration.ofHours(1)

    fun plan(stay: Stay, now: Instant, use24Hour: Boolean, notifications: NotificationSettings = NotificationSettings()): List<StayReminder> {
        val t = TimeFormats(use24Hour)
        val z = stay.timeZone
        val out = mutableListOf<StayReminder>()
        val extras = listOfNotNull(stay.confirmation?.let { "Confirmation $it" }, stay.address).joinToString(" · ")

        if (notifications.isOn(NotificationKind.STAY_CHECK_IN)) {
            val time = t.clock(stay.checkInAt, z)
            out += StayReminder(
                stay.id, stay.tripId, StayReminderType.CHECK_IN, stay.checkInAt,
                "Check-in at ${stay.name}",
                (if (stay.checkInTime != null) "Check-in opens now ($time)." else "Check-in usually opens around $time.") +
                    " ${nights(stay.nights)}." + if (extras.isNotEmpty()) " $extras" else "",
            )
        }
        if (notifications.isOn(NotificationKind.STAY_CHECK_OUT)) {
            val deadline = t.clock(stay.checkOutAt, z)
            out += StayReminder(
                stay.id, stay.tripId, StayReminderType.CHECK_OUT, stay.checkOutAt.minus(CHECK_OUT_LEAD),
                "Check out of ${stay.name} by $deadline",
                (if (stay.checkOutTime != null) "Check-out is at $deadline, in an hour." else "Check-out is usually around $deadline; confirm with the host or front desk.") +
                    (stay.confirmation?.let { " Confirmation $it." } ?: ""),
            )
        }
        return out.filter { it.at.isAfter(now) }
    }

    private fun nights(n: Int) = if (n == 1) "1 night" else "$n nights"
}
