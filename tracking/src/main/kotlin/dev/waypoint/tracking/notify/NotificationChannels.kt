package dev.waypoint.tracking.notify

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightEventType.AIRCRAFT_SWAP
import dev.waypoint.core.model.FlightEventType.ARRIVAL_DELAY
import dev.waypoint.core.model.FlightEventType.BAGGAGE_BELT
import dev.waypoint.core.model.FlightEventType.BOARDING
import dev.waypoint.core.model.FlightEventType.CANCELLED
import dev.waypoint.core.model.FlightEventType.DELAY
import dev.waypoint.core.model.FlightEventType.DEPARTED
import dev.waypoint.core.model.FlightEventType.DIVERTED
import dev.waypoint.core.model.FlightEventType.EARLY
import dev.waypoint.core.model.FlightEventType.GATE_ASSIGNED
import dev.waypoint.core.model.FlightEventType.GATE_CHANGE
import dev.waypoint.core.model.FlightEventType.INBOUND_DELAYED
import dev.waypoint.core.model.FlightEventType.INBOUND_DEPARTED
import dev.waypoint.core.model.FlightEventType.INBOUND_LANDED
import dev.waypoint.core.model.FlightEventType.LANDED
import dev.waypoint.core.model.FlightEventType.TERMINAL_CHANGE

/** One channel per event type so each can be tuned (or silenced) in system settings. */
object NotificationChannels {
    const val LIVE = "live_tracking"
    const val CONNECTIONS = "tight_connections"
    const val PASSPORT = "reminder_passport"
    const val STAY_CHECK_IN = "stay_check_in"
    const val STAY_CHECK_OUT = "stay_check_out"
    private const val GROUP_STAYS = "stays"
    private const val GROUP_REMINDERS = "reminders"

    fun reminderChannel(t: dev.waypoint.core.domain.reminders.ReminderType) = "reminder_" + t.name.lowercase()
    private const val GROUP_CHANGES = "flight_changes"
    private const val GROUP_AIRCRAFT = "aircraft"

    fun idFor(type: FlightEventType) = "event_" + type.name.lowercase()

    private fun label(type: FlightEventType) = when (type) {
        DELAY -> "Delays"
        EARLY -> "Earlier times"
        ARRIVAL_DELAY -> "Late arrival (on-time departure)"
        GATE_ASSIGNED -> "Gate assigned"
        GATE_CHANGE -> "Gate changes"
        TERMINAL_CHANGE -> "Terminal changes"
        CANCELLED -> "Cancellations"
        DIVERTED -> "Diversions"
        BOARDING -> "Boarding"
        DEPARTED -> "Departed"
        LANDED -> "Landed"
        BAGGAGE_BELT -> "Baggage belt"
        AIRCRAFT_SWAP -> "Aircraft changes"
        INBOUND_DELAYED -> "Inbound delay warning"
        INBOUND_DEPARTED -> "Inbound aircraft departed"
        INBOUND_LANDED -> "Inbound aircraft landed"
    }

    private fun importance(type: FlightEventType) = when (type) {
        CANCELLED, DIVERTED, GATE_CHANGE, INBOUND_DELAYED -> NotificationManager.IMPORTANCE_HIGH
        DEPARTED, INBOUND_DEPARTED, INBOUND_LANDED -> NotificationManager.IMPORTANCE_LOW
        else -> NotificationManager.IMPORTANCE_DEFAULT
    }

    private fun group(type: FlightEventType) =
        if (type in setOf(INBOUND_DELAYED, INBOUND_DEPARTED, INBOUND_LANDED, AIRCRAFT_SWAP)) GROUP_AIRCRAFT else GROUP_CHANGES

    fun ensure(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannelGroups(
            listOf(
                NotificationChannelGroup(GROUP_CHANGES, "Flight changes"),
                NotificationChannelGroup(GROUP_AIRCRAFT, "Your aircraft"),
                NotificationChannelGroup(GROUP_REMINDERS, "Reminders"),
                NotificationChannelGroup(GROUP_STAYS, "Stays"),
            ),
        )
        val channels = FlightEventType.entries.map { t ->
            NotificationChannel(idFor(t), label(t), importance(t)).apply { group = group(t) }
        } + dev.waypoint.core.domain.reminders.ReminderType.entries.map { t ->
            val label = when (t) {
                dev.waypoint.core.domain.reminders.ReminderType.CHECK_IN -> "Check-in opens"
                dev.waypoint.core.domain.reminders.ReminderType.LEAVE_FOR_AIRPORT -> "Leave for the airport"
                dev.waypoint.core.domain.reminders.ReminderType.BOARDING_SOON -> "Boarding soon"
            }
            NotificationChannel(reminderChannel(t), label, NotificationManager.IMPORTANCE_HIGH).apply { group = GROUP_REMINDERS }
        } + NotificationChannel(PASSPORT, "Passport expiry", NotificationManager.IMPORTANCE_DEFAULT).apply {
            group = GROUP_REMINDERS
        } + NotificationChannel(STAY_CHECK_IN, "Stay check-in", NotificationManager.IMPORTANCE_DEFAULT).apply {
            group = GROUP_STAYS
        } + NotificationChannel(STAY_CHECK_OUT, "Stay check-out", NotificationManager.IMPORTANCE_HIGH).apply {
            group = GROUP_STAYS
        } + NotificationChannel(CONNECTIONS, "Tight connections", NotificationManager.IMPORTANCE_HIGH).apply {
            group = GROUP_CHANGES
        } + NotificationChannel(LIVE, "Live departure countdown", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Ongoing notification during the final hours before departure"
            setShowBadge(false)
        }
        nm.createNotificationChannels(channels)
    }
}
