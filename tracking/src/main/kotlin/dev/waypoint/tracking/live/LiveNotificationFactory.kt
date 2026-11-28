package dev.waypoint.tracking.live

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.tracking.R
import dev.waypoint.tracking.notify.FlightIntents
import dev.waypoint.tracking.notify.NotificationChannels

/**
 * "PR218 · PER → MNL" / "Departs in 2h 14m · Gate 12 · On time".
 * The countdown is a system chronometer counting down to the expected departure, so it
 * ticks every second without the app waking up; text refreshes on each poll.
 */
internal object LiveNotificationFactory {
    const val NOTIFICATION_ID = 7001

    /** Last rendered flights, so re-calls to startForeground show real content immediately. */
    @Volatile var current: List<FlightWithBooking> = emptyList()

    fun placeholderOrCurrent(context: Context): Notification =
        if (current.isEmpty()) placeholder(context) else build(context, current)

    fun placeholder(context: Context): Notification = base(context)
        .setContentTitle("Tracking your departure")
        .setContentText("Checking latest status…")
        .build()

    fun build(context: Context, flights: List<FlightWithBooking>): Notification {
        val next = flights.minByOrNull { it.flight.live.departure.best ?: java.time.Instant.MAX }
            ?: return placeholder(context)
        val f = next.flight
        val status = StatusSummaries.of(f.live)
        val parts = buildList {
            f.live.departureGate?.let { add("Gate $it") } ?: f.live.departureTerminal?.let { add("Terminal $it") }
            add(status.label)
            next.booking?.seat?.let { add("Seat $it") }
        }
        val more = if (flights.size > 1) " · +${flights.size - 1} more" else ""
        val b = base(context)
            .setContentTitle("${f.ident.display} · ${f.origin.code} → ${f.destination.code}")
            .setContentText(parts.joinToString(" · ") + more)
            .setSubText("Departs in")
            .setContentIntent(FlightIntents.openFlight(context, f.id))
        f.live.departure.best?.let { dep ->
            b.setWhen(dep.toEpochMilli()).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
        }
        return b.build()
    }

    private fun base(context: Context) = NotificationCompat.Builder(context, NotificationChannels.LIVE)
        .setSmallIcon(R.drawable.ic_stat_waypoint)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setPriority(NotificationCompat.PRIORITY_LOW)
}
