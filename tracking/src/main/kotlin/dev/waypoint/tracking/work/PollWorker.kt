package dev.waypoint.tracking.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.waypoint.tracking.PollCycle
import dev.waypoint.tracking.TrackingScheduler
import dev.waypoint.tracking.live.LiveTrackingService
import kotlin.coroutines.cancellation.CancellationException

/**
 * Executes every due poll that isn't owned by the live service, then schedules the next run.
 * Always succeeds: failures are recorded per flight and retried by the schedule, never by
 * WorkManager's exponential backoff (which would ignore the budget).
 */
@HiltWorker
class PollWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val cycle: PollCycle,
    private val scheduler: TrackingScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            cycle.runDue(select = { !it.wantsLiveService || !LiveTrackingService.isRunning })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Swallow: one bad flight must not stop tracking for the others.
        } finally {
            runCatching { scheduler.apply() }
        }
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "waypoint-poll"
        const val TAG = "waypoint-poll"
    }
}
