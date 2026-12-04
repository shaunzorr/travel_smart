package dev.waypoint.core.model

import java.time.LocalTime

data class AppSettings(
    val monthlyBudgetUsd: Double = DEFAULT_BUDGET_USD,
    val delayThresholdMinutes: Int = 10,
    val turnaroundMinutes: Int = 45,
    val quietHours: QuietHours = QuietHours(),
    val use24HourClock: Boolean = false,
    val useMiles: Boolean = false,
    /** Forecasts from Open-Meteo (sends airport coordinates only). */
    val showWeather: Boolean = true,
    /** Real airline logos fetched from a public CDN; off = offline monogram badges. */
    val showAirlineLogos: Boolean = true,
    val hasApiKey: Boolean = false,
    /** A Claude API key is saved: booking import (share to Waypoint) is on. */
    val hasClaudeKey: Boolean = false,
    val reminders: ReminderSettings = ReminderSettings(),
    /** Which notification kinds are on (Settings → Notifications). */
    val notifications: NotificationSettings = NotificationSettings(),
) {
    companion object {
        /** AeroAPI Personal tier monthly free allowance. */
        const val DEFAULT_BUDGET_USD = 5.0
    }
}

/** Reminder timing. Whether each reminder is on lives in [NotificationSettings]. */
data class ReminderSettings(
    /** Used when the airline isn't in the built-in table. */
    val checkInHoursDefault: Int = 24,
    /** How long before departure you want to be at the airport. */
    val airportBufferMinutes: Int = 120,
    val driveMinutes: Int = 30,
)

data class QuietHours(
    val enabled: Boolean = false,
    val start: LocalTime = LocalTime.of(22, 0),
    val end: LocalTime = LocalTime.of(7, 0),
)
