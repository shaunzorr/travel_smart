package dev.waypoint.tracking.live

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.tracking.Alarms
import dev.waypoint.tracking.PollCycle
import dev.waypoint.tracking.TrackingScheduler
import dev.waypoint.tracking.notify.NotificationChannels
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Short-lived foreground service for the final hours before departure.
 *
 * Type `specialUse` (Android 14+): none of the predefined types fit "poll a flight status API
 * on a timer and show a countdown". `dataSync` was the alternative but is capped at 6 h per
 * 24 h on Android 15 and slated for deprecation. Self-imposed cap: [MAX_RUNTIME].
 *
 * Ticks are driven by `setExactAndAllowWhileIdle` alarms rather than `delay()`: a coroutine
 * delay doesn't fire while the CPU sleeps in Doze, an allow-while-idle alarm does (≥ ~9 min
 * apart in deep Doze, which suits a 10-minute cadence). Each tick holds a 60 s wakelock.
 */
@AndroidEntryPoint
class LiveTrackingService : Service() {

    @Inject lateinit var cycle: PollCycle
    @Inject lateinit var scheduler: TrackingScheduler
    @Inject lateinit var clock: AppClock

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tickLock = Mutex()
    private var startedAt: Instant? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must call startForeground promptly on every start, including alarm ticks.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, LiveNotificationFactory.NOTIFICATION_ID, LiveNotificationFactory.placeholderOrCurrent(this), type)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        if (startedAt == null) startedAt = clock.now()
        scope.launch { tick() }
        return START_NOT_STICKY
    }

    private suspend fun tick() = tickLock.withLock {
        val wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "waypoint:live-tick")
        wakeLock.acquire(Duration.ofSeconds(60).toMillis())
        try {
            cycle.runDue(select = { it.wantsLiveService }, slack = Duration.ofSeconds(90))
            val live = cycle.plans().filter { it.wantsLiveService }
            val overCap = startedAt?.let { Duration.between(it, clock.now()) > MAX_RUNTIME } == true
            if (live.isEmpty() || overCap) {
                shutdown()
                return@withLock
            }
            LiveNotificationFactory.current = live.map { it.item }
            NotificationManagerCompat.from(this).runCatching {
                notify(LiveNotificationFactory.NOTIFICATION_ID, LiveNotificationFactory.build(this@LiveTrackingService, live.map { it.item }))
            }
            val next = live.mapNotNull { it.decision.at }.minOrNull() ?: clock.now().plus(Duration.ofMinutes(10))
            Alarms.setWakeup(getSystemService(AlarmManager::class.java), next, tickIntent(this))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep the service alive; try again next tick.
            Alarms.setWakeup(getSystemService(AlarmManager::class.java), clock.now().plus(Duration.ofMinutes(10)), tickIntent(this))
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private suspend fun shutdown() {
        getSystemService(AlarmManager::class.java).cancel(tickIntent(this))
        isRunning = false
        LiveNotificationFactory.current = emptyList()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        runCatching { scheduler.apply() } // hand remaining flights back to WorkManager
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Only time-limited FGS types get this; kept for safety if the type ever changes.
        scope.launch { shutdown() }
    }

    override fun onDestroy() {
        isRunning = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile var isRunning: Boolean = false
            private set

        /** 4 h window + 30 min grace + slack for delays. */
        val MAX_RUNTIME: Duration = Duration.ofHours(8)
        private const val REQUEST_TICK = 4002

        fun startIntent(context: Context) = Intent(context, LiveTrackingService::class.java)

        private fun tickIntent(context: Context): PendingIntent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, REQUEST_TICK, startIntent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            } else {
                PendingIntent.getService(context, REQUEST_TICK, startIntent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            }
    }
}
