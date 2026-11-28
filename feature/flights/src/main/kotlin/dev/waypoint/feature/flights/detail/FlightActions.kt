package dev.waypoint.feature.flights.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import dev.waypoint.core.model.FlightWithBooking

/** Outbound intents for a flight. No calendar account of our own: the user's calendar app decides. */
internal object FlightActions {

    fun share(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, "Share flight status"))
    }

    fun addToCalendar(context: Context, item: FlightWithBooking) {
        val f = item.flight
        val dep = f.live.departure.best ?: return
        val arr = f.live.arrival.best ?: dep.plusSeconds(3600)
        val description = buildList {
            item.booking?.bookingReference?.let { add("Booking $it") }
            item.booking?.seat?.let { add("Seat $it") }
            f.live.departureTerminal?.let { add("Departs Terminal $it") }
            add("Added by Waypoint — times may change; the app has the latest.")
        }.joinToString("\n")
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, "✈ ${f.label} ${f.origin.code} → ${f.destination.code}")
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, dep.toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, arr.toEpochMilli())
            .putExtra(CalendarContract.Events.EVENT_TIMEZONE, f.origin.timeZone.id)
            .putExtra(CalendarContract.Events.EVENT_END_TIMEZONE, f.destination.timeZone.id)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, f.origin.name ?: f.origin.displayCity)
            .putExtra(CalendarContract.Events.DESCRIPTION, description)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No calendar app found", Toast.LENGTH_SHORT).show()
        }
    }
}
