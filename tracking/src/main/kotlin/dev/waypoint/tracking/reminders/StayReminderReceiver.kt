package dev.waypoint.tracking.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.waypoint.core.common.coroutines.ApplicationScope
import dev.waypoint.core.domain.reminders.StayReminderType
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@AndroidEntryPoint
class StayReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: StayReminderScheduler
    @Inject lateinit var notifier: ReminderNotifier
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val stayId = intent.getLongExtra(EXTRA_STAY, -1)
        val type = intent.getStringExtra(EXTRA_TYPE)?.let { t -> StayReminderType.entries.firstOrNull { it.name == t } } ?: return
        val pending = goAsync()
        scope.launch {
            try {
                scheduler.due(stayId, type)?.let(notifier::showStay)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_STAY = "stay_id"
        const val EXTRA_TYPE = "stay_reminder_type"
    }
}
