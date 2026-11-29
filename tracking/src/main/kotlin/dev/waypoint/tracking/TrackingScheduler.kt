package dev.waypoint.tracking

import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.domain.polling.PollMode
import dev.waypoint.core.domain.polling.PollingTable
import dev.waypoint.tracking.live.LiveTrackingService
import dev.waypoint.tracking.receiver.LiveWindowReceiver
import dev.waypoint.tracking.work.PollWorker
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Turns per-flight decisions into OS scheduling:
 *  - one unique WorkManager job at the earliest non-live poll (network-constrained),
 *  - the live foreground service when a flight is inside its final-hours window,
 *  - an exact alarm at the start of the next live window (the only reliable way to start a
 *    foreground service from the background on Android 12+).
 */
@Singleton
class TrackingScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cycle: PollCycle,
    private val clock: AppClock,
    private val reminders: dev.waypoint.tracking.reminders.ReminderScheduler,
    private val stayReminders: dev.waypoint.tracking.reminders.StayReminderScheduler,
    private val surfaces: dev.waypoint.core.data.tracking.FlightSurfaces,
) {
    private val mutex = Mutex()

    /** Set when the OS refused to start the live service; WorkManager then covers live flights. */
    @Volatile private var liveServiceUnavailable = false

    suspend fun apply() = mutex.withLock {
        val now = clock.now()
        val plans = cycle.plans(now)

        val workAt = plans.filter { !it.wantsLiveService || liveServiceUnavailable }
            .mapNotNull { p -> p.decision.at?.let { at -> if (p.decision.mode == PollMode.LIVE) at.coerceAtLeast(now.plus(WORKER_LIVE_FALLBACK)) else at } }
            .minOrNull()
        scheduleWork(workAt, now)

        runCatching { reminders.apply() } // reminder times follow the latest estimates
        runCatching { stayReminders.apply() }
        runCatching { surfaces.refresh() }

        val live = plans.filter { it.wantsLiveService }
        val liveNow = live.any { p -> p.decision.at?.let { !it.isAfter(now.plus(p.decision.interval ?: Duration.ZERO)) } == true }
        when {
            liveNow -> startLiveService()
            live.isNotEmpty() -> scheduleLiveWindowAlarm(live.mapNotNull { it.decision.at }.min())
            else -> cancelLiveWindowAlarm()
        }
    }

    private fun scheduleWork(at: Instant?, now: Instant) {
        val wm = WorkManager.getInstance(context)
        if (at == null) {
            wm.cancelUniqueWork(PollWorker.UNIQUE_NAME)
            return
        }
        val delay = Duration.between(now, at).coerceAtLeast(Duration.ZERO)
        val request = OneTimeWorkRequestBuilder<PollWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(PollWorker.TAG)
            .build()
        wm.enqueueUniqueWork(PollWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /** Safe from foreground, from an exact alarm, or from the service itself. */
    fun startLiveService(): Boolean {
        val started = try {
            ContextCompat.startForegroundService(context, LiveTrackingService.startIntent(context))
            true
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (API 31+) extends IllegalStateException.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e !is ForegroundServiceStartNotAllowedException) throw e
            false
        }
        liveServiceUnavailable = !started
        return started
    }

    private fun alarmManager() = context.getSystemService(AlarmManager::class.java)

    private fun liveWindowIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_LIVE_WINDOW,
        Intent(context, LiveWindowReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun scheduleLiveWindowAlarm(at: Instant) {
        Alarms.setWakeup(alarmManager(), at, liveWindowIntent())
    }

    private fun cancelLiveWindowAlarm() = alarmManager().cancel(liveWindowIntent())

    companion object {
        private const val REQUEST_LIVE_WINDOW = 4001

        /** If the live service can't run, WorkManager covers live flights at its own floor. */
        val WORKER_LIVE_FALLBACK: Duration = Duration.ofMinutes(15)

        init {
            check(PollingTable.rows.isNotEmpty())
        }
    }
}

internal object Alarms {
    /** Exact when permitted; otherwise the closest inexact Doze-safe alarm. */
    fun setWakeup(am: AlarmManager, at: Instant, pi: PendingIntent) {
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exactAllowed) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
        }
    }
}
