package dev.waypoint.data.weather

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.FixedAppClock
import dev.waypoint.core.model.WeatherCondition
import dev.waypoint.core.network.WaypointJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Test

class OpenMeteoTest {
    private val fixture = javaClass.classLoader!!.getResource("open_meteo_perth.json")!!.readText()
    private val clock = FixedAppClock(Instant.parse("2026-03-09T00:00:00Z"))
    private val requests = mutableListOf<HttpRequestData>()

    private fun provider(status: HttpStatusCode = HttpStatusCode.OK) = OpenMeteoProvider(
        HttpClient(MockEngine { r -> requests += r; respond(fixture, status, headersOf(HttpHeaders.ContentType, "application/json")) }) { expectSuccess = false },
        WaypointJson,
        clock,
    )

    @Test fun `picks the nearest hour and maps WMO codes`() = runTest {
        val r = provider().forecast(-31.9403, 115.9669, Instant.parse("2026-03-10T15:55:00Z")) as Outcome.Success
        val f = r.value!!
        assertThat(f.at).isEqualTo(Instant.parse("2026-03-10T16:00:00Z"))
        assertThat(f.condition).isEqualTo(WeatherCondition.CLOUDY)
        assertThat(f.temperatureC).isEqualTo(22.8)
        assertThat(f.precipitationProbability).isEqualTo(10)
        val req = requests.single()
        assertThat(req.url.parameters["latitude"]).isEqualTo("-31.940")
        assertThat(req.url.parameters["start_date"]).isEqualTo("2026-03-10")
        assertThat(req.url.parameters["timezone"]).isEqualTo("GMT")
    }

    @Test fun `beyond the forecast horizon makes no request`() = runTest {
        val r = provider().forecast(0.0, 0.0, Instant.parse("2026-05-01T00:00:00Z")) as Outcome.Success
        assertThat(r.value).isNull()
        assertThat(requests).isEmpty()
    }

    @Test fun `http errors are reported, not thrown`() = runTest {
        val r = provider(HttpStatusCode.TooManyRequests).forecast(0.0, 0.0, Instant.parse("2026-03-10T00:00:00Z")) as Outcome.Failure
        assertThat(r.error).isEqualTo(AppError.Http(429, null))
    }

    @Test fun codes() {
        assertThat(OpenMeteoProvider.condition(95)).isEqualTo(WeatherCondition.THUNDERSTORM)
        assertThat(OpenMeteoProvider.condition(81)).isEqualTo(WeatherCondition.SHOWERS)
        assertThat(OpenMeteoProvider.condition(null)).isEqualTo(WeatherCondition.UNKNOWN)
    }
}
