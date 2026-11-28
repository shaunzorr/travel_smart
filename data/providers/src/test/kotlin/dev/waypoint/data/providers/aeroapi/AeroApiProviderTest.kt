package dev.waypoint.data.providers.aeroapi

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.FixedAppClock
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.network.WaypointJson
import dev.waypoint.data.providers.TrackedFlightRef
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AeroApiProviderTest {

    private val requests = mutableListOf<HttpRequestData>()
    private val usage = RecordingUsage()
    private val clock = FixedAppClock(Instant.parse("2026-03-09T12:00:00Z"))
    private var key: String? = "secret-key"

    private fun provider(handler: suspend MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData): AeroApiProvider {
        val engine = MockEngine { req -> requests += req; handler(req) }
        val client = AeroApiClient(HttpClient(engine) { expectSuccess = false }, WaypointJson, { key }, usage, clock)
        return AeroApiProvider(client, AeroApiNormalizer(FakeDirectory()), clock)
    }

    private fun MockRequestHandleScope.json(fixture: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(Fixtures.read(fixture), status, headersOf(HttpHeaders.ContentType, "application/json"))

    private val pr218 = FlightIdentParser.parse("PR218")!!

    @Test fun `near-term search uses flights endpoint, sends key, filters to local date and logs cost`() = runTest {
        val p = provider { json("flights_pr218_scheduled.json") }
        val r = p.search(pr218, LocalDate.of(2026, 3, 10)) as Outcome.Success
        // Fixture holds the 9th and 10th; only the 10th (local Perth date) survives.
        assertThat(r.value).hasSize(1)
        assertThat(r.value[0].providerFlightId).isEqualTo("PAL218-1773000000-schedule-0001")
        val req = requests.single()
        assertThat(req.url.encodedPath).isEqualTo("/aeroapi/flights/PR218")
        assertThat(req.url.parameters["ident_type"]).isEqualTo("designator")
        assertThat(req.url.parameters["max_pages"]).isEqualTo("1")
        assertThat(req.headers["x-apikey"]).isEqualTo("secret-key")
        assertThat(usage.logs.single().estimatedCostUsd).isEqualTo(AeroApiCosts.FLIGHTS_BY_IDENT)
        assertThat(usage.logs.single().endpoint).isEqualTo(AeroApiEndpoint.FLIGHTS_IDENT.label)
    }

    @Test fun `search window is clamped to the provider horizon`() = runTest {
        val p = provider { json("flights_pr218_scheduled.json") }
        p.search(pr218, LocalDate.of(2026, 3, 10))
        val end = Instant.parse(requests.single().url.parameters["end"]!!)
        assertThat(end).isAtMost(clock.now().plusSeconds(48 * 3600))
    }

    @Test fun `far-future search uses schedules endpoint`() = runTest {
        val p = provider { json("schedules_pr218.json") }
        val r = p.search(pr218, LocalDate.of(2026, 4, 20)) as Outcome.Success
        assertThat(r.value).hasSize(1)
        assertThat(r.value[0].scheduleOnly).isTrue()
        val req = requests.single()
        assertThat(req.url.encodedPath).isEqualTo("/aeroapi/schedules/2026-04-19/2026-04-22")
        assertThat(req.url.parameters["airline"]).isEqualTo("PR")
        assertThat(req.url.parameters["flight_number"]).isEqualTo("218")
        assertThat(usage.logs.single().estimatedCostUsd).isEqualTo(AeroApiCosts.SCHEDULES)
    }

    @Test fun `empty live result falls back to schedules`() = runTest {
        val p = provider { req ->
            if (req.url.encodedPath.contains("/flights/")) respond("""{"flights":[]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            else json("schedules_pr218.json")
        }
        p.search(pr218, LocalDate.of(2026, 3, 10))
        assertThat(requests.map { it.url.encodedPath.split('/')[2] }).containsExactly("flights", "schedules").inOrder()
    }

    @Test fun `multi-leg flight number returns each leg departing that day`() = runTest {
        val p = provider { json("flights_multileg_5j.json") }
        val r = p.search(FlightIdentParser.parse("5J241")!!, LocalDate.of(2026, 3, 10)) as Outcome.Success
        assertThat(r.value.map { "${it.origin.iata}-${it.destination.iata}" }).containsExactly("CEB-MNL", "MNL-PER").inOrder()
    }

    @Test fun `codeshare search keeps my ident and exposes operator`() = runTest {
        val p = provider { json("flights_pr218_scheduled.json") }
        val qf = FlightIdentParser.parse("QF4218")!!
        val r = p.search(qf, LocalDate.of(2026, 3, 10)) as Outcome.Success
        assertThat(r.value.single().ident.display).isEqualTo("QF4218")
        assertThat(r.value.single().operatingIdent).isEqualTo("PR218")
    }

    @Test fun `status by fa_flight_id when known`() = runTest {
        val p = provider { json("flights_pr218_enroute.json") }
        val ref = TrackedFlightRef(pr218, LocalDate.of(2026, 3, 10), "PAL218-1773000000-schedule-0001", "PER", Instant.parse("2026-03-10T15:55:00Z"))
        val r = p.status(ref, preferSchedule = false) as Outcome.Success
        assertThat(r.value!!.live.departure.actual).isNotNull()
        assertThat(requests.single().url.encodedPath).isEqualTo("/aeroapi/flights/PAL218-1773000000-schedule-0001")
        assertThat(requests.single().url.parameters["ident_type"]).isEqualTo("fa_flight_id")
    }

    @Test fun `status without id searches and picks closest departure from same origin`() = runTest {
        val p = provider { json("flights_pr218_scheduled.json") }
        clock.instant = Instant.parse("2026-03-09T00:00:00Z")
        val ref = TrackedFlightRef(pr218, LocalDate.of(2026, 3, 10), null, "PER", Instant.parse("2026-03-10T15:55:00Z"))
        val r = p.status(ref, preferSchedule = false) as Outcome.Success
        assertThat(r.value!!.providerFlightId).isEqualTo("PAL218-1773000000-schedule-0001")
    }

    @Test fun `inbound lookup`() = runTest {
        val p = provider { json("flights_inbound_pr217.json") }
        val r = p.inbound("PAL217-1772980000-airline-0202") as Outcome.Success
        assertThat(r.value!!.ident).isEqualTo("PR217")
    }

    @Test fun `missing key fails without a request`() = runTest {
        key = null
        val p = provider { json("flights_pr218_scheduled.json") }
        val r = p.search(pr218, LocalDate.of(2026, 3, 10))
        assertThat((r as Outcome.Failure).error).isEqualTo(AppError.NoApiKey)
        assertThat(requests).isEmpty()
        assertThat(usage.logs).isEmpty()
    }

    @Test fun `401 maps to unauthorized and costs nothing`() = runTest {
        val p = provider { json("error_401.json", HttpStatusCode.Unauthorized) }
        val r = p.search(pr218, LocalDate.of(2026, 3, 10)) as Outcome.Failure
        assertThat(r.error).isEqualTo(AppError.Unauthorized("Invalid API key"))
        assertThat(usage.logs.single().estimatedCostUsd).isEqualTo(0.0)
        assertThat(usage.logs.single().success).isFalse()
    }

    @Test fun `429 maps to rate limited`() = runTest {
        val p = provider { respond("", HttpStatusCode.TooManyRequests, headersOf("Retry-After", "30")) }
        val r = p.search(pr218, LocalDate.of(2026, 3, 10)) as Outcome.Failure
        assertThat(r.error).isEqualTo(AppError.RateLimited(30))
    }

    @Test fun `network failure maps to offline`() = runTest {
        val p = provider { throw IOException("no route") }
        val r = p.search(pr218, LocalDate.of(2026, 3, 10)) as Outcome.Failure
        assertThat(r.error).isEqualTo(AppError.Offline)
    }

    @Test fun `garbage body maps to parse error`() = runTest {
        val p = provider { respond("<html>", HttpStatusCode.OK) }
        val r = p.search(pr218, LocalDate.of(2026, 3, 10)) as Outcome.Failure
        assertThat(r.error).isInstanceOf(AppError.Parse::class.java)
    }
}

class AeroApiHistoryTest {
    private val requests = mutableListOf<io.ktor.client.request.HttpRequestData>()
    private val usage = RecordingUsage()
    private val clock = dev.waypoint.core.common.time.FixedAppClock(java.time.Instant.parse("2026-06-01T00:00:00Z"))

    private fun provider(): AeroApiProvider {
        val engine = io.ktor.client.engine.mock.MockEngine { req ->
            requests += req
            respond(Fixtures.read("flights_pr218_arrived.json"), io.ktor.http.HttpStatusCode.OK, io.ktor.http.headersOf(io.ktor.http.HttpHeaders.ContentType, "application/json"))
        }
        val client = AeroApiClient(io.ktor.client.HttpClient(engine) { expectSuccess = false }, dev.waypoint.core.network.WaypointJson, { "k" }, usage, clock)
        return AeroApiProvider(client, AeroApiNormalizer(FakeDirectory()), clock)
    }

    @Test fun `history uses the history endpoint, filters to local date and costs the history rate`() = kotlinx.coroutines.test.runTest {
        val p = provider()
        val r = p.history(dev.waypoint.core.domain.ident.FlightIdentParser.parse("PR218")!!, java.time.LocalDate.of(2026, 3, 10)) as Outcome.Success
        assertThat(r.value).hasSize(1)
        assertThat(r.value[0].live.arrival.actual).isNotNull()
        assertThat(requests.single().url.encodedPath).isEqualTo("/aeroapi/history/flights/PR218")
        assertThat(usage.logs.single().estimatedCostUsd).isEqualTo(AeroApiCosts.HISTORY)
    }

    @Test fun `live window boundary`() {
        val p = provider()
        assertThat(p.isWithinLiveWindow(java.time.LocalDate.of(2026, 5, 25))).isTrue()
        assertThat(p.isWithinLiveWindow(java.time.LocalDate.of(2026, 5, 1))).isFalse()
    }
}
