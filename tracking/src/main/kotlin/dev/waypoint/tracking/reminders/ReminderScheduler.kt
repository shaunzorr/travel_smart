package dev.waypoint.tracking.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.domain.reminders.Reminder
import dev.waypoint.core.domain.reminders.ReminderPlanner
import dev.waypoint.core.domain.reminders.ReminderType
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.tracking.Alarms
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps one alarm per (flight, reminder type), recomputed on every re-plan so times follow
 * delays. Alarms carry only ids; [ReminderReceiver] re-plans from fresh data before posting,
 * so a deleted or retimed flight can never produce a stale reminder.
 */
@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val flights: FlightRepository,
    private val settings: SettingsRepository,
    private val reference: ReferenceRepository,
    private val notifier: ReminderNotifier,
    private val clock: AppClock,
) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    suspend fun apply() {
        val s = settings.current()
        val now = clock.now()
        val upcoming = flights.trackable().filter { !it.flight.isHistorical }
        for (item in upcoming) {
            val planned = ReminderPlanner.plan(item.flight, item.booking, s.reminders, now, s.use24HourClock, s.notifications).associateBy { it.type }
            for (type in ReminderType.entries) {
                val pi = pendingIntent(item.flight.id, type)
                val r = planned[type]
                if (r == null) alarms.cancel(pi) else Alarms.setWakeup(alarms, r.at, pi)
            }
        }
        checkPassport(upcoming)
    }

    /** Re-plans one reminder at fire time; returns it only if it's still due (± tolerance). */
    suspend fun dueReminder(flightId: Long, type: ReminderType): Pair<Reminder, FlightWithBooking>? {
        val item = flights.trackable().firstOrNull { it.flight.id == flightId } ?: return null
        val s = settings.current()
        val now = clock.now()
        // Plan as if slightly earlier so a reminder firing right on time still counts as future.
        val r = ReminderPlanner.plan(item.flight, item.booking, s.reminders, now.minus(TOLERANCE), s.use24HourClock, s.notifications)
            .firstOrNull { it.type == type } ?: return null
        val early = java.time.Duration.between(now, r.at)
        return if (early <= TOLERANCE) r to item else null // moved later (e.g. a delay): the new alarm handles it
    }

    private suspend fun checkPassport(upcoming: List<FlightWithBooking>) {
        val s = settings.current()
        if (!s.notifications.isOn(dev.waypoint.core.model.NotificationKind.PASSPORT)) return
        val expiry = settings.currentProfile().passportExpiry ?: return
        val warned = settings.passportWarnedFlights()
        for (item in upcoming) {
            val f = item.flight
            if (f.id in warned) continue
            val o = reference.airport(f.origin.code)?.countryCode
            val d = reference.airport(f.destination.code)?.countryCode
            val international = o != null && d != null && o != d
            if (ReminderPlanner.passportWarning(expiry, f.localDepartureDate, international)) {
                notifier.passport(f, expiry)
                settings.markPassportWarned(f.id)
            }
        }
    }

    private fun pendingIntent(flightId: Long, type: ReminderType): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode(flightId, type),
        Intent(context, ReminderReceiver::class.java)
            .putExtra(ReminderReceiver.EXTRA_FLIGHT, flightId)
            .putExtra(ReminderReceiver.EXTRA_TYPE, type.name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        val TOLERANCE: java.time.Duration = java.time.Duration.ofMinutes(10)
        fun requestCode(flightId: Long, type: ReminderType) = 10_000 + (flightId.toInt() * 8) + type.ordinal
    }
}
