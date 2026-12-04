package dev.waypoint.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import dev.waypoint.core.model.AppSettings
import dev.waypoint.core.model.NotificationSettings
import dev.waypoint.core.model.QuietHours
import dev.waypoint.core.model.ReminderSettings
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Non-secret preferences. Secrets live in [ApiKeyStore]. */
@Singleton
class SettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val apiKeys: ApiKeyStore,
) {
    private object Keys {
        val budget = doublePreferencesKey("monthly_budget_usd")
        val delayThreshold = intPreferencesKey("delay_threshold_min")
        val turnaround = intPreferencesKey("turnaround_min")
        val quietEnabled = booleanPreferencesKey("quiet_enabled")
        val quietStart = intPreferencesKey("quiet_start_min")
        val quietEnd = intPreferencesKey("quiet_end_min")
        val use24h = booleanPreferencesKey("use_24h")
        val useMiles = booleanPreferencesKey("use_miles")
        val weather = booleanPreferencesKey("show_weather")
        val logos = booleanPreferencesKey("show_logos")
        val notificationsOff = androidx.datastore.preferences.core.stringSetPreferencesKey("notifications_off")
        // Legacy (pre-notification-manager) reminder switches: read once, migrated on first write.
        val remCheckIn = booleanPreferencesKey("rem_check_in")
        val remLeave = booleanPreferencesKey("rem_leave")
        val remBoarding = booleanPreferencesKey("rem_boarding")
        val remPassport = booleanPreferencesKey("rem_passport")
        val checkInHours = intPreferencesKey("check_in_hours")
        val bufferMin = intPreferencesKey("airport_buffer_min")
        val driveMin = intPreferencesKey("drive_min")
    }

    val settings: Flow<AppSettings> = combine(
        dataStore.data.map(::fromPrefs),
        apiKeys.observeHasKey(ApiKeyStore.AEROAPI),
        apiKeys.observeHasKey(ApiKeyStore.ANTHROPIC),
    ) { s, hasKey, hasClaude -> s.copy(hasApiKey = hasKey, hasClaudeKey = hasClaude) }

    suspend fun current(): AppSettings = settings.first()

    private fun fromPrefs(p: Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            monthlyBudgetUsd = p[Keys.budget] ?: d.monthlyBudgetUsd,
            delayThresholdMinutes = p[Keys.delayThreshold] ?: d.delayThresholdMinutes,
            turnaroundMinutes = p[Keys.turnaround] ?: d.turnaroundMinutes,
            quietHours = QuietHours(
                enabled = p[Keys.quietEnabled] ?: d.quietHours.enabled,
                start = p[Keys.quietStart]?.let(::minuteOfDay) ?: d.quietHours.start,
                end = p[Keys.quietEnd]?.let(::minuteOfDay) ?: d.quietHours.end,
            ),
            use24HourClock = p[Keys.use24h] ?: d.use24HourClock,
            useMiles = p[Keys.useMiles] ?: d.useMiles,
            showWeather = p[Keys.weather] ?: d.showWeather,
            showAirlineLogos = p[Keys.logos] ?: d.showAirlineLogos,
            reminders = d.reminders.let { r ->
                ReminderSettings(
                    checkInHoursDefault = p[Keys.checkInHours] ?: r.checkInHoursDefault,
                    airportBufferMinutes = p[Keys.bufferMin] ?: r.airportBufferMinutes,
                    driveMinutes = p[Keys.driveMin] ?: r.driveMinutes,
                )
            },
            notifications = notifications(p),
        )
    }

    private fun minuteOfDay(m: Int): LocalTime = LocalTime.of(m / 60 % 24, m % 60)
    private fun LocalTime.minuteOfDay(): Int = hour * 60 + minute

    suspend fun setMonthlyBudget(usd: Double) {
        dataStore.edit { it[Keys.budget] = usd.coerceAtLeast(0.0) }
    }
    suspend fun setDelayThreshold(minutes: Int) {
        dataStore.edit { it[Keys.delayThreshold] = minutes.coerceIn(1, 120) }
    }
    suspend fun setTurnaround(minutes: Int) {
        dataStore.edit { it[Keys.turnaround] = minutes.coerceIn(10, 240) }
    }
    /** Writes the full set and drops the legacy reminder switches it now includes. */
    suspend fun setNotifications(n: NotificationSettings) {
        dataStore.edit {
            it[Keys.notificationsOff] = NotificationPrefsCodec.encode(n)
            it.remove(Keys.remCheckIn); it.remove(Keys.remLeave); it.remove(Keys.remBoarding); it.remove(Keys.remPassport)
        }
    }

    private fun notifications(p: Preferences): NotificationSettings = NotificationPrefsCodec.decode(
        p[Keys.notificationsOff],
        NotificationPrefsCodec.Legacy(p[Keys.remCheckIn], p[Keys.remLeave], p[Keys.remBoarding], p[Keys.remPassport]),
    )

    suspend fun setReminders(r: ReminderSettings) {
        dataStore.edit {
            it[Keys.checkInHours] = r.checkInHoursDefault.coerceIn(1, 168)
            it[Keys.bufferMin] = r.airportBufferMinutes.coerceIn(0, 360)
            it[Keys.driveMin] = r.driveMinutes.coerceIn(0, 360)
        }
    }

    /** Flights already warned about passport expiry (warn once per flight). */
    private val passportWarned = androidx.datastore.preferences.core.stringSetPreferencesKey("passport_warned")

    suspend fun passportWarnedFlights(): Set<Long> =
        dataStore.data.first()[passportWarned].orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    suspend fun markPassportWarned(flightId: Long) {
        dataStore.edit { it[passportWarned] = it[passportWarned].orEmpty() + flightId.toString() }
    }

    suspend fun setShowWeather(b: Boolean) {
        dataStore.edit { it[Keys.weather] = b }
    }
    suspend fun setShowLogos(b: Boolean) {
        dataStore.edit { it[Keys.logos] = b }
    }
    suspend fun setUseMiles(enabled: Boolean) {
        dataStore.edit { it[Keys.useMiles] = enabled }
    }
    suspend fun setUse24Hour(enabled: Boolean) {
        dataStore.edit { it[Keys.use24h] = enabled }
    }
    suspend fun setQuietHours(q: QuietHours) {
        dataStore.edit {
            it[Keys.quietEnabled] = q.enabled
            it[Keys.quietStart] = q.start.minuteOfDay()
            it[Keys.quietEnd] = q.end.minuteOfDay()
        }
    }
}
