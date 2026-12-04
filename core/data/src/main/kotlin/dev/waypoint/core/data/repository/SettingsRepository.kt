package dev.waypoint.core.data.repository

import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.dao.ProfileDao
import dev.waypoint.core.datastore.ApiKeyStore
import dev.waypoint.core.datastore.SettingsStore
import dev.waypoint.core.model.AppSettings
import dev.waypoint.core.model.Profile
import dev.waypoint.core.model.QuietHours
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class SettingsRepository @Inject constructor(
    private val store: SettingsStore,
    private val keys: ApiKeyStore,
    private val profileDao: ProfileDao,
    private val cloudBackup: dev.waypoint.core.datastore.CloudBackupPrefs,
) {
    /** Opt-in Android/Google backup (end-to-end encrypted, off by default). */
    val cloudBackupEnabled: Boolean get() = cloudBackup.enabled
    val lastCloudBackup: java.time.Instant? get() = cloudBackup.lastBackup
    fun setCloudBackup(on: Boolean) = cloudBackup.setEnabled(on)

    val settings: Flow<AppSettings> = store.settings
    val profile: Flow<Profile> = profileDao.observe().map { it?.toModel() ?: Profile() }

    suspend fun current(): AppSettings = store.current()
    suspend fun currentProfile(): Profile = profileDao.get()?.toModel() ?: Profile()

    suspend fun apiKey(): String? = keys.get(ApiKeyStore.AEROAPI)
    suspend fun setApiKey(key: String) = keys.set(ApiKeyStore.AEROAPI, key)
    suspend fun clearApiKey() = keys.clear(ApiKeyStore.AEROAPI)

    suspend fun claudeKey(): String? = keys.get(ApiKeyStore.ANTHROPIC)
    suspend fun setClaudeKey(key: String) = keys.set(ApiKeyStore.ANTHROPIC, key.trim())
    suspend fun clearClaudeKey() = keys.clear(ApiKeyStore.ANTHROPIC)

    suspend fun setBudget(usd: Double) = store.setMonthlyBudget(usd)
    suspend fun setDelayThreshold(min: Int) = store.setDelayThreshold(min)
    suspend fun setTurnaround(min: Int) = store.setTurnaround(min)
    suspend fun setQuietHours(q: QuietHours) = store.setQuietHours(q)
    suspend fun setUse24Hour(b: Boolean) = store.setUse24Hour(b)
    suspend fun setUseMiles(b: Boolean) = store.setUseMiles(b)
    suspend fun setShowWeather(b: Boolean) = store.setShowWeather(b)
    suspend fun setShowLogos(b: Boolean) = store.setShowLogos(b)
    suspend fun setReminders(r: dev.waypoint.core.model.ReminderSettings) = store.setReminders(r)
    suspend fun setNotifications(n: dev.waypoint.core.model.NotificationSettings) = store.setNotifications(n)
    suspend fun passportWarnedFlights() = store.passportWarnedFlights()
    suspend fun markPassportWarned(flightId: Long) = store.markPassportWarned(flightId)
    suspend fun saveProfile(p: Profile) = profileDao.upsert(p.toEntity())
}
