package dev.waypoint.core.domain.reminders

import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings
import dev.waypoint.core.model.ReminderSettings
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

enum class ReminderType { CHECK_IN, LEAVE_FOR_AIRPORT, BOARDING_SOON }

data class Reminder(
    val flightId: Long,
    val type: ReminderType,
    val at: Instant,
    val title: String,
    val text: String,
    /** Opened by the notification's action, e.g. the airline's check-in. */
    val link: String? = null,
)

/**
 * Time-based reminders for one upcoming flight. Pure: callers re-run it after every poll, so
 * leave-for-airport and boarding times follow the latest departure estimate automatically.
 *
 * AeroAPI never reports boarding, so "boarding soon" is time-based: [BOARDING_LEAD] before
 * the expected departure (most airlines board 30–45 min out; we nudge at the early end).
 */
object ReminderPlanner {
    val BOARDING_LEAD: Duration = Duration.ofMinutes(45)

    /**
     * Online check-in opening, where airlines differ from the usual 24 h. Kept deliberately
     * short: only carriers whose 48 h window is long-standing. Everything else uses the
     * user's default (Settings), and a booking's own check-in time overrides both.
     */
    val CHECK_IN_HOURS: Map<String, Int> = mapOf(
        "EK" to 48, "SQ" to 48, "CX" to 48, "QR" to 48,
    )

    fun plan(
        flight: Flight,
        booking: Booking?,
        settings: ReminderSettings,
        now: Instant,
        use24Hour: Boolean,
        notifications: NotificationSettings = NotificationSettings(),
    ): List<Reminder> {
        if (flight.isHistorical || flight.live.isCancelled || flight.live.hasDeparted) return emptyList()
        val sched = flight.live.departure.scheduled ?: return emptyList()
        val expected = flight.live.departure.best ?: sched
        val t = TimeFormats(use24Hour)
        val zone = flight.origin.timeZone
        val label = flight.label
        val out = mutableListOf<Reminder>()

        if (notifications.isOn(NotificationKind.CHECK_IN_OPENS)) {
            val airline = flight.ident?.airlineIata
            val hours = CHECK_IN_HOURS[airline] ?: settings.checkInHoursDefault
            val at = booking?.checkInOpensAt ?: sched.minus(Duration.ofHours(hours.toLong()))
            out += Reminder(
                flight.id, ReminderType.CHECK_IN, at,
                "Check-in is open · $label",
                "Online check-in for $label ${flight.origin.code} → ${flight.destination.code} should now be open." +
                    (booking?.bookingReference?.let { " Booking ref $it." } ?: ""),
                link = checkInLink(flight),
            )
        }

        if (notifications.isOn(NotificationKind.LEAVE_FOR_AIRPORT)) {
            val buffer = Duration.ofMinutes((booking?.leaveBufferMinutes ?: settings.airportBufferMinutes).toLong())
            val drive = Duration.ofMinutes((booking?.driveMinutes ?: settings.driveMinutes).toLong())
            val at = expected.minus(buffer).minus(drive)
            val delayed = Duration.between(sched, expected).toMinutes() >= 5
            out += Reminder(
                flight.id, ReminderType.LEAVE_FOR_AIRPORT, at,
                "Time to leave for ${flight.origin.code}",
                "Leave now for $label: departs ${t.clock(expected, zone)}" + (if (delayed) " (delayed)" else "") +
                    " · ${drive.toMinutes()} min drive" + (flight.live.departureTerminal?.let { " · Terminal $it" } ?: ""),
            )
        }

        if (notifications.isOn(NotificationKind.BOARDING_SOON)) {
            val gate = flight.live.departureGate
            out += Reminder(
                flight.id, ReminderType.BOARDING_SOON, expected.minus(BOARDING_LEAD),
                "Boarding soon · $label",
                "Boarding usually starts about now" + (gate?.let { " at gate $it" } ?: "") +
                    ". Departs ${t.clock(expected, zone)}" + (booking?.seat?.let { " · Seat $it" } ?: "") + ".",
            )
        }
        return out.filter { it.at.isAfter(now) }
    }

    /**
     * Passport must be valid 6 months beyond travel for most international entries.
     * Only international flights (different countries) count.
     */
    fun passportWarning(expiry: LocalDate?, flightDate: LocalDate, international: Boolean): Boolean =
        expiry != null && international && expiry.isBefore(flightDate.plusMonths(6))

    /** Airline-agnostic: a web search reliably lands on the right check-in page; hard-coded URLs rot. */
    fun checkInLink(flight: Flight): String? {
        val airline = flight.ident?.airlineIata ?: flight.ident?.airlineIcao ?: return null
        val q = URLEncoder.encode("$airline airline online check-in ${flight.label}", "UTF-8")
        return "https://www.google.com/search?q=$q"
    }
}
