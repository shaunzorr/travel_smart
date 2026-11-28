package dev.waypoint.data.weather

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.common.time.AppClock
import io.ktor.client.HttpClient
import javax.inject.Singleton
import kotlinx.serialization.json.Json

@Module
@InstallIn(SingletonComponent::class)
internal object WeatherModule {
    @Provides @Singleton
    fun weather(http: HttpClient, json: Json, clock: AppClock): WeatherProvider = OpenMeteoProvider(http, json, clock)
}
