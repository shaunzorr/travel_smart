package dev.waypoint.tracking.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.waypoint.core.common.coroutines.ApplicationScope
import dev.waypoint.core.domain.reminders.ReminderType
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var notifier: ReminderNotifier
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val flightId = intent.getLongExtra(EXTRA_FLIGHT, -1)
        val type = intent.getStringExtra(EXTRA_TYPE)?.let { t -> ReminderType.entries.firstOrNull { it.name == t } } ?: return
        val pending = goAsync()
        scope.launch {
            try {
                scheduler.dueReminder(flightId, type)?.let { (r, item) -> notifier.show(r, item) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_FLIGHT = "flight_id"
        const val EXTRA_TYPE = "reminder_type"
    }
}
