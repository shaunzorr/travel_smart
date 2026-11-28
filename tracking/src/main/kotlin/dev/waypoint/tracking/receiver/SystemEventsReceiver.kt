package dev.waypoint.tracking.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.waypoint.core.data.tracking.TrackingController
import javax.inject.Inject

/** Alarms don't survive reboot, and clock/zone changes shift every countdown. */
@AndroidEntryPoint
class SystemEventsReceiver : BroadcastReceiver() {
    @Inject lateinit var controller: TrackingController

    override fun onReceive(context: Context, intent: Intent) {
        controller.reschedule()
    }
}
