package dev.waypoint.core.model

import java.time.Instant

enum class WeatherCondition { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, FREEZING_RAIN, SNOW, SHOWERS, THUNDERSTORM, UNKNOWN }

/** Forecast for one hour at one place. */
data class WeatherForecast(
    val at: Instant,
    val condition: WeatherCondition,
    val temperatureC: Double,
    val precipitationProbability: Int?,
    val windKmh: Double?,
)
