package dev.waypoint.data.providers.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.data.providers.AirportDirectory
import dev.waypoint.data.providers.ApiKeyProvider
import dev.waypoint.data.providers.ApiUsageRecorder
import dev.waypoint.data.providers.FlightDataProvider
import dev.waypoint.data.providers.aeroapi.AeroApiClient
import dev.waypoint.data.providers.aeroapi.AeroApiNormalizer
import dev.waypoint.data.providers.aeroapi.AeroApiProvider
import io.ktor.client.HttpClient
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/** Swap or add providers here. A second provider = one new class + one binding (with a qualifier). */
@Module
@InstallIn(SingletonComponent::class)
internal object ProvidersModule {

    @Provides @Singleton
    fun flightDataProvider(
        http: HttpClient,
        json: Json,
        keys: ApiKeyProvider,
        recorder: ApiUsageRecorder,
        directory: AirportDirectory,
        clock: AppClock,
    ): FlightDataProvider = AeroApiProvider(
        client = AeroApiClient(http, json, keys, recorder, clock),
        normalizer = AeroApiNormalizer(directory),
        clock = clock,
    )
}
