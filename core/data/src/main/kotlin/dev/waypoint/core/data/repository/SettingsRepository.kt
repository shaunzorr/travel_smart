package dev.waypoint.core.data.repository

import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.dao.ProfileDao
import dev.waypoint.core.datastore.ApiKeyStore
import dev.waypoint.core.datastore.SettingsStore
import dev.waypoint.core.model.AppSettings
import dev.waypoint.core.model.Profile
import dev.waypoint.core.model.QuietHours
import dev.waypoint.data.providers.ApiKeyProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class SettingsRepository @Inject constructor(
    private val store: SettingsStore,
    private val keys: ApiKeyStore,
    private val profileDao: ProfileDao,
) : ApiKeyProvider {
    val settings: Flow<AppSettings> = store.settings
    val profile: Flow<Profile> = profileDao.observe().map { it?.toModel() ?: Profile() }

    suspend fun current(): AppSettings = store.current()
    suspend fun currentProfile(): Profile = profileDao.get()?.toModel() ?: Profile()

    override suspend fun key(): String? = keys.get(ApiKeyStore.AEROAPI)
    suspend fun setApiKey(key: String) = keys.set(ApiKeyStore.AEROAPI, key)
    suspend fun clearApiKey() = keys.clear(ApiKeyStore.AEROAPI)

    suspend fun setBudget(usd: Double) = store.setMonthlyBudget(usd)
    suspend fun setDelayThreshold(min: Int) = store.setDelayThreshold(min)
    suspend fun setTurnaround(min: Int) = store.setTurnaround(min)
    suspend fun setQuietHours(q: QuietHours) = store.setQuietHours(q)
    suspend fun setUse24Hour(b: Boolean) = store.setUse24Hour(b)
    suspend fun saveProfile(p: Profile) = profileDao.upsert(p.toEntity())
}
