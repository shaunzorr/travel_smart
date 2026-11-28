package dev.waypoint.tracking.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.tracking.TrackingScheduler
import javax.inject.Inject

/** Fired by an exact alarm at the start of a live window; exact alarms may start a FGS. */
@AndroidEntryPoint
class LiveWindowReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: TrackingScheduler
    @Inject lateinit var controller: TrackingController

    override fun onReceive(context: Context, intent: Intent) {
        if (!scheduler.startLiveService()) controller.reschedule() // falls back to WorkManager
    }
}
