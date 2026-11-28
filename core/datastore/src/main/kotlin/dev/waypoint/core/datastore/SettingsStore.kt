package dev.waypoint.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import dev.waypoint.core.model.AppSettings
import dev.waypoint.core.model.QuietHours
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
    }

    val settings: Flow<AppSettings> = combine(
        dataStore.data.map(::fromPrefs),
        apiKeys.observeHasKey(ApiKeyStore.AEROAPI),
    ) { s, hasKey -> s.copy(hasApiKey = hasKey) }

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
