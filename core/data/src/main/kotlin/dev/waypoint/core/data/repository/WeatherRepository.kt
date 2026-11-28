package dev.waypoint.core.data.repository

import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.WeatherForecast
import dev.waypoint.data.weather.WeatherProvider
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Weather at an airport at a time, cached for an hour so opening screens repeatedly is free. */
@Singleton
class WeatherRepository @Inject constructor(
    private val provider: WeatherProvider,
    private val reference: ReferenceRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) {
    private data class Key(val code: String, val hour: Instant)
    private data class Entry(val value: WeatherForecast?, val fetchedAt: Instant)
    private val cache = ConcurrentHashMap<Key, Entry>()

    suspend fun forecast(airport: AirportPoint, at: Instant): WeatherForecast? {
        if (!settings.current().showWeather) return null
        val key = Key(airport.code, at.truncatedTo(ChronoUnit.HOURS))
        cache[key]?.takeIf { Duration.between(it.fetchedAt, clock.now()) < TTL }?.let { return it.value }
        val coords = reference.airport(airport.code) ?: return null
        val r = provider.forecast(coords.latitude, coords.longitude, at)
        val value = (r as? Outcome.Success)?.value
        if (r is Outcome.Success) cache[key] = Entry(value, clock.now())
        return value
    }

    private companion object { val TTL: Duration = Duration.ofHours(1) }
}
