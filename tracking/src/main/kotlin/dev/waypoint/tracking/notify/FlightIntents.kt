package dev.waypoint.tracking.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Deep links back into the app without :tracking knowing the activity class. */
object FlightIntents {
    const val EXTRA_FLIGHT_ID = dev.waypoint.core.common.AppLinks.EXTRA_FLIGHT_ID
    const val EXTRA_TRIP_ID = dev.waypoint.core.common.AppLinks.EXTRA_TRIP_ID

    fun openTrip(context: Context, tripId: Long): PendingIntent {
        val intent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent())
            .putExtra(EXTRA_TRIP_ID, tripId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 900_000 + tripId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun openFlight(context: Context, flightId: Long): PendingIntent {
        val intent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent())
            .putExtra(EXTRA_FLIGHT_ID, flightId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            flightId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
