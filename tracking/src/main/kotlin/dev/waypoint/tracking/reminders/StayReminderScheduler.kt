package dev.waypoint.tracking.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.domain.reminders.StayReminder
import dev.waypoint.core.domain.reminders.StayReminderPlanner
import dev.waypoint.core.domain.reminders.StayReminderType
import dev.waypoint.tracking.Alarms
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One exact alarm per (stay, check-in/out), re-planned with the flight reminders. Like flight
 * reminders, alarms carry only ids and [StayReminderReceiver] re-plans before posting, so an
 * edited, deleted or switched-off stay can never ring with stale details.
 */
@Singleton
class StayReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trips: TripRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    suspend fun apply() {
        val s = settings.current()
        val now = clock.now()
        for (stay in trips.currentAndUpcomingStays()) {
            val planned = StayReminderPlanner.plan(stay, now, s.use24HourClock, s.notifications).associateBy { it.type }
            for (type in StayReminderType.entries) {
                val pi = pendingIntent(stay.id, type)
                val r = planned[type]
                if (r == null) alarms.cancel(pi) else Alarms.setWakeup(alarms, r.at, pi)
            }
        }
    }

    suspend fun due(stayId: Long, type: StayReminderType): StayReminder? {
        val stay = trips.stay(stayId) ?: return null
        val s = settings.current()
        val now = clock.now()
        val r = StayReminderPlanner.plan(stay, now.minus(ReminderScheduler.TOLERANCE), s.use24HourClock, s.notifications)
            .firstOrNull { it.type == type } ?: return null
        return r.takeIf { Duration.between(now, it.at) <= ReminderScheduler.TOLERANCE }
    }

    private fun pendingIntent(stayId: Long, type: StayReminderType): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode(stayId, type),
        Intent(context, StayReminderReceiver::class.java)
            .putExtra(StayReminderReceiver.EXTRA_STAY, stayId)
            .putExtra(StayReminderReceiver.EXTRA_TYPE, type.name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        /** Distinct from flight reminder codes (10_000 + id*8 + type). */
        fun requestCode(stayId: Long, type: StayReminderType) = 700_000_000 + (stayId.toInt() * 2) + type.ordinal
    }
}
