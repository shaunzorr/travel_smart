package dev.waypoint.data.weather

import dev.waypoint.core.common.Outcome
import dev.waypoint.core.model.WeatherForecast
import java.time.Instant

/** Weather source. Open-Meteo today; another provider = one more implementation. */
interface WeatherProvider {
    /** Forecast for the hour nearest [at]; null when [at] is outside the forecast range. */
    suspend fun forecast(lat: Double, lon: Double, at: Instant): Outcome<WeatherForecast?>
}
