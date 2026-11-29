package dev.waypoint.tracking.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.domain.reminders.Reminder
import dev.waypoint.core.domain.reminders.ReminderType
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.tracking.R
import dev.waypoint.tracking.notify.FlightIntents
import dev.waypoint.tracking.notify.NotificationChannels
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Reminders ignore quiet hours: you scheduled the travel, so a 4 a.m. "leave now" must ring. */
@Singleton
class ReminderNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    fun show(r: Reminder, item: FlightWithBooking) {
        val b = base(NotificationChannels.reminderChannel(r.type), r.title, r.text, item.flight.id)
        r.link?.let { url ->
            val pi = PendingIntent.getActivity(
                context, r.flightId.toInt() + 77,
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
            b.addAction(0, "Check in", pi)
        }
        post(ReminderScheduler.requestCode(r.flightId, r.type), b)
    }

    fun showStay(r: dev.waypoint.core.domain.reminders.StayReminder) {
        val channel = when (r.type) {
            dev.waypoint.core.domain.reminders.StayReminderType.CHECK_IN -> NotificationChannels.STAY_CHECK_IN
            dev.waypoint.core.domain.reminders.StayReminderType.CHECK_OUT -> NotificationChannels.STAY_CHECK_OUT
        }
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_waypoint)
            .setContentTitle(r.title)
            .setContentText(r.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(r.text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(FlightIntents.openTrip(context, r.tripId))
        post(StayReminderScheduler.requestCode(r.stayId, r.type), b)
    }

    fun passport(f: Flight, expiry: LocalDate) {
        val text = "Your passport expires $expiry, less than 6 months after ${f.label} to ${f.destination.displayCity} on ${f.localDepartureDate}. Many countries refuse entry — check the rules now."
        post(600_000 + f.id.toInt(), base(NotificationChannels.PASSPORT, "Passport expiry warning", text, f.id))
    }

    private fun base(channel: String, title: String, text: String, flightId: Long) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_waypoint)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setAutoCancel(true)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setContentIntent(FlightIntents.openFlight(context, flightId))

    private fun post(id: Int, b: NotificationCompat.Builder) {
        val ok = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (ok) runCatching { NotificationManagerCompat.from(context).notify(id, b.build()) }
    }
}
