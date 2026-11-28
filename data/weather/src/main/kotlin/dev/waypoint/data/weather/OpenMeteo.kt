package dev.waypoint.data.weather

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.model.WeatherCondition
import dev.waypoint.core.model.WeatherForecast
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class OpenMeteoResponse(val hourly: Hourly? = null) {
    @Serializable
    data class Hourly(
        val time: List<String> = emptyList(),
        @SerialName("temperature_2m") val temperature: List<Double?> = emptyList(),
        @SerialName("weather_code") val code: List<Int?> = emptyList(),
        @SerialName("precipitation_probability") val precipitation: List<Int?> = emptyList(),
        @SerialName("wind_speed_10m") val wind: List<Double?> = emptyList(),
    )
}

/**
 * Open-Meteo (open-meteo.com): free, no key, no account. Only the airport's coordinates are
 * sent — never the user's location. Hourly forecast, up to 16 days ahead.
 */
internal class OpenMeteoProvider(
    private val http: HttpClient,
    private val json: Json,
    private val clock: AppClock,
    private val baseUrl: String = "https://api.open-meteo.com/v1/forecast",
) : WeatherProvider {

    override suspend fun forecast(lat: Double, lon: Double, at: Instant): Outcome<WeatherForecast?> {
        val now = clock.now()
        if (at.isAfter(now.plus(HORIZON)) || at.isBefore(now.minus(Duration.ofDays(1)))) return Outcome.Success(null)
        val day = at.atOffset(ZoneOffset.UTC).toLocalDate()
        val body = try {
            val r = http.get(baseUrl) {
                parameter("latitude", "%.3f".format(java.util.Locale.US, lat))
                parameter("longitude", "%.3f".format(java.util.Locale.US, lon))
                parameter("hourly", "temperature_2m,weather_code,precipitation_probability,wind_speed_10m")
                parameter("timezone", "GMT")
                parameter("start_date", day.toString())
                parameter("end_date", day.plusDays(1).toString())
            }
            if (r.status.value !in 200..299) return Outcome.Failure(AppError.Http(r.status.value, null))
            r.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return Outcome.Failure(AppError.Offline)
        } catch (e: Exception) {
            return Outcome.Failure(AppError.Unexpected(e.message))
        }
        return try {
            Outcome.Success(nearestHour(json.decodeFromString(OpenMeteoResponse.serializer(), body), at))
        } catch (e: Exception) {
            Outcome.Failure(AppError.Parse(e.message))
        }
    }

    companion object {
        val HORIZON: Duration = Duration.ofDays(15)

        internal fun nearestHour(r: OpenMeteoResponse, at: Instant): WeatherForecast? {
            val h = r.hourly ?: return null
            val idx = h.time.indices.minByOrNull { i ->
                Duration.between(LocalDateTime.parse(h.time[i]).toInstant(ZoneOffset.UTC), at).abs()
            } ?: return null
            val t = h.temperature.getOrNull(idx) ?: return null
            return WeatherForecast(
                at = LocalDateTime.parse(h.time[idx]).toInstant(ZoneOffset.UTC),
                condition = condition(h.code.getOrNull(idx)),
                temperatureC = t,
                precipitationProbability = h.precipitation.getOrNull(idx),
                windKmh = h.wind.getOrNull(idx),
            )
        }

        /** WMO weather interpretation codes. */
        fun condition(code: Int?): WeatherCondition = when (code) {
            0 -> WeatherCondition.CLEAR
            1, 2 -> WeatherCondition.PARTLY_CLOUDY
            3 -> WeatherCondition.CLOUDY
            45, 48 -> WeatherCondition.FOG
            51, 53, 55 -> WeatherCondition.DRIZZLE
            56, 57, 66, 67 -> WeatherCondition.FREEZING_RAIN
            61, 63, 65 -> WeatherCondition.RAIN
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
            80, 81, 82 -> WeatherCondition.SHOWERS
            95, 96, 99 -> WeatherCondition.THUNDERSTORM
            else -> WeatherCondition.UNKNOWN
        }
    }
}
