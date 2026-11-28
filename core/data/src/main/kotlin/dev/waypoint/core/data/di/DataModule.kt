package dev.waypoint.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.UsageRepository
import dev.waypoint.data.providers.AirportDirectory
import dev.waypoint.data.providers.ApiKeyProvider
import dev.waypoint.data.providers.ApiUsageRecorder

/**
 * Satisfies the ports :data:providers declares. Adapters (not the repositories themselves)
 * implement them, so provider types never leak to modules that only use repositories.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {
    @Provides fun usageRecorder(repo: UsageRepository) = ApiUsageRecorder { repo.record(it) }
    @Provides fun airportDirectory(repo: ReferenceRepository) = AirportDirectory { repo.point(it) }
    @Provides fun apiKeyProvider(repo: SettingsRepository) = ApiKeyProvider { repo.apiKey() }
}
