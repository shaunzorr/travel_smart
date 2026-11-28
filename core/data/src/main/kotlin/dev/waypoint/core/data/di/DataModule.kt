package dev.waypoint.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.UsageRepository
import dev.waypoint.data.providers.AirportDirectory
import dev.waypoint.data.providers.ApiKeyProvider
import dev.waypoint.data.providers.ApiUsageRecorder

/** Satisfies the ports :data:providers declares, so providers never touch storage directly. */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds abstract fun usageRecorder(impl: UsageRepository): ApiUsageRecorder
    @Binds abstract fun airportDirectory(impl: ReferenceRepository): AirportDirectory
    @Binds abstract fun apiKeyProvider(impl: SettingsRepository): ApiKeyProvider
}
