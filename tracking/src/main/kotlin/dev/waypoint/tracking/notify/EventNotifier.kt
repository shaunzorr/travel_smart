package dev.waypoint.tracking.notify

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.domain.notify.Delivery
import dev.waypoint.core.domain.notify.NotificationPolicy
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightEvent
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.tracking.R
import javax.inject.Inject
import javax.inject.Singleton

/** Posts change events as local notifications, honouring per-flight toggles and quiet hours. */
@Singleton
class EventNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) {
    private val inboundTypes = setOf(FlightEventType.INBOUND_DELAYED, FlightEventType.INBOUND_DEPARTED, FlightEventType.INBOUND_LANDED)

    /** @return ids of events actually shown. */
    suspend fun notify(flight: Flight, booking: Booking?, events: List<FlightEvent>): List<Long> {
        if (events.isEmpty() || !canPost()) return emptyList()
        val prefs = booking?.notifications
        val current = settings.current()
        val quiet = current.quietHours
        // Quiet hours follow where the phone is (device zone), not home: night is local night.
        val zone = clock.zone()
        val nm = NotificationManagerCompat.from(context)
        val shown = mutableListOf<Long>()
        for (e in events) {
            val allowed = if (e.type in inboundTypes) prefs?.inboundWarnings ?: true else prefs?.changes ?: true
            if (!allowed || !current.notifications.isOn(NotificationKind.forEvent(e.type))) continue
            val delivery = NotificationPolicy.delivery(e.type, clock.now(), zone, quiet, flight.live.departure.best)
            val n = NotificationCompat.Builder(context, NotificationChannels.idFor(e.type))
                .setSmallIcon(R.drawable.ic_stat_waypoint)
                .setContentTitle("${flight.label} · ${flight.origin.code} → ${flight.destination.code}")
                .setContentText(e.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(e.message))
                .setWhen(e.occurredAt.toEpochMilli())
                .setShowWhen(true)
                .setAutoCancel(true)
                .setGroup("flight-${flight.id}")
                .setSilent(delivery == Delivery.SILENT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(FlightIntents.openFlight(context, flight.id))
                .build()
            try {
                nm.notify(e.id.toInt(), n)
                shown += e.id
            } catch (_: SecurityException) {
                // Permission revoked between check and post — never crash for a notification.
            }
        }
        return shown
    }

    /** A delay squeezed a connection below the threshold (or made it look missed). */
    suspend fun notifyConnection(c: dev.waypoint.core.domain.trips.Connection) {
        if (!canPost() || !settings.current().notifications.isOn(NotificationKind.TIGHT_CONNECTION)) return
        val text = if (c.isMissed) {
            "${c.inbound.label} now arrives after ${c.outbound.label} departs. Your connection at ${c.airportCode} looks missed — contact the airline."
        } else {
            "Only ${dev.waypoint.core.common.time.Countdown.formatDuration(c.time)} to connect at ${c.airportCode} from ${c.inbound.label} to ${c.outbound.label}."
        }
        val n = NotificationCompat.Builder(context, NotificationChannels.CONNECTIONS)
            .setSmallIcon(R.drawable.ic_stat_waypoint)
            .setContentTitle(if (c.isMissed) "Connection at risk" else "Tight connection")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(FlightIntents.openFlight(context, c.outbound.id))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(CONNECTION_ID_BASE + c.outbound.id.toInt(), n) }
    }

    private companion object { const val CONNECTION_ID_BASE = 500_000 }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
