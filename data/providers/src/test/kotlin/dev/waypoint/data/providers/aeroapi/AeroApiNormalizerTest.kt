package dev.waypoint.data.providers.aeroapi

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.network.WaypointJson
import dev.waypoint.data.providers.aeroapi.dto.AeroFlightsResponse
import dev.waypoint.data.providers.aeroapi.dto.AeroSchedulesResponse
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AeroApiNormalizerTest {
    private val normalizer = AeroApiNormalizer(FakeDirectory())

    private fun flights(name: String) = WaypointJson.decodeFromString(AeroFlightsResponse.serializer(), Fixtures.read(name)).flights
    private fun schedules(name: String) = WaypointJson.decodeFromString(AeroSchedulesResponse.serializer(), Fixtures.read(name)).scheduled

    @Test fun `scheduled flight normalises identity, airports and gate times`() = runTest {
        val f = normalizer.flight(flights("flights_pr218_scheduled.json")[0])!!
        assertThat(f.ident.display).isEqualTo("PR218")
        assertThat(f.ident.airlineIcao).isEqualTo("PAL")
        assertThat(f.providerFlightId).isEqualTo("PAL218-1773000000-schedule-0001")
        assertThat(f.codeshares).containsExactly("QF4218")
        assertThat(f.origin.iata).isEqualTo("PER")
        assertThat(f.origin.timeZone).isEqualTo(ZoneId.of("Australia/Perth"))
        assertThat(f.destination.city).isEqualTo("Manila")
        assertThat(f.live.status).isEqualTo(FlightStatus.SCHEDULED)
        // Gate (out/in) times, not runway (off/on).
        assertThat(f.live.departure.scheduled).isEqualTo(Instant.parse("2026-03-10T15:55:00Z"))
        assertThat(f.live.arrival.scheduled).isEqualTo(Instant.parse("2026-03-10T21:20:00Z"))
        assertThat(f.live.departureTerminal).isEqualTo("1")
        assertThat(f.live.departureGate).isNull()
        assertThat(f.live.registration).isNull()
        assertThat(f.inboundProviderFlightId).isNull()
        assertThat(f.scheduleOnly).isFalse()
    }

    @Test fun `delayed estimate yields DELAYED status with gate and inbound id`() = runTest {
        val f = normalizer.flight(flights("flights_pr218_scheduled.json")[1])!!
        assertThat(f.live.status).isEqualTo(FlightStatus.DELAYED)
        assertThat(f.live.departure.delay!!.toMinutes()).isEqualTo(45)
        assertThat(f.live.departureGate).isEqualTo("52")
        assertThat(f.live.registration).isEqualTo("RP-C9930")
        assertThat(f.inboundProviderFlightId).isEqualTo("PAL217-1772880000-airline-0101")
    }

    @Test fun `en route has actual departure and takeoff`() = runTest {
        val f = normalizer.flight(flights("flights_pr218_enroute.json")[0])!!
        assertThat(f.live.status).isEqualTo(FlightStatus.EN_ROUTE)
        assertThat(f.live.departure.actual).isEqualTo(Instant.parse("2026-03-10T16:13:00Z"))
        assertThat(f.live.actualTakeoff).isEqualTo(Instant.parse("2026-03-10T16:27:00Z"))
        assertThat(f.live.arrival.estimated).isEqualTo(Instant.parse("2026-03-10T21:35:00Z"))
        assertThat(f.live.hasDeparted).isTrue()
        assertThat(f.live.hasLanded).isFalse()
        assertThat(f.live.arrivalGate).isEqualTo("8")
    }

    @Test fun `arrived has belt and landing times`() = runTest {
        val f = normalizer.flight(flights("flights_pr218_arrived.json")[0])!!
        assertThat(f.live.status).isEqualTo(FlightStatus.ARRIVED)
        assertThat(f.live.baggageBelt).isEqualTo("7")
        assertThat(f.live.actualLanding).isEqualTo(Instant.parse("2026-03-10T21:19:00Z"))
        assertThat(f.live.arrival.actual).isEqualTo(Instant.parse("2026-03-10T21:28:00Z"))
    }

    @Test fun cancelled() = runTest {
        val f = normalizer.flight(flights("flights_cancelled.json")[0])!!
        assertThat(f.live.status).isEqualTo(FlightStatus.CANCELLED)
        assertThat(f.live.isCancelled).isTrue()
    }

    @Test fun `diverted reports new destination`() = runTest {
        val f = normalizer.flight(flights("flights_diverted.json")[0])!!
        assertThat(f.live.status).isEqualTo(FlightStatus.DIVERTED)
        assertThat(f.live.divertedTo).isEqualTo("CEB")
        assertThat(f.destination.iata).isEqualTo("CEB")
    }

    @Test fun `inbound flight`() = runTest {
        val i = normalizer.inbound(flights("flights_inbound_pr217.json")[0])
        assertThat(i.ident).isEqualTo("PR217")
        assertThat(i.originCity).isEqualTo("Manila")
        assertThat(i.status).isEqualTo(FlightStatus.EN_ROUTE)
        assertThat(i.hasDeparted).isTrue()
        assertThat(i.hasLanded).isFalse()
        assertThat(i.arrival.delay!!.toMinutes()).isEqualTo(70)
    }

    @Test fun `schedules resolve airports through the bundled directory`() = runTest {
        val f = normalizer.scheduled(schedules("schedules_pr218.json")[0])!!
        assertThat(f.scheduleOnly).isTrue()
        assertThat(f.origin.timeZone).isEqualTo(ZoneId.of("Australia/Perth"))
        assertThat(f.live.departure.scheduled).isEqualTo(Instant.parse("2026-04-20T15:55:00Z"))
        assertThat(f.live.aircraftType).isEqualTo("A321")
        assertThat(f.providerFlightId).isNull()
    }

    @Test fun `codeshare schedule exposes operating flight`() = runTest {
        val f = normalizer.scheduled(schedules("schedules_codeshare_qf4218.json")[0])!!
        assertThat(f.ident.display).isEqualTo("QF4218")
        assertThat(f.operatingIdent).isEqualTo("PR218")
    }

    @Test fun `unknown airport without timezone is dropped not guessed`() = runTest {
        val dto = flights("flights_cancelled.json")[0]
        val noTz = dto.copy(origin = dto.origin!!.copy(timezone = null, code = "ZZZZ", codeIata = "ZZZ", codeIcao = "ZZZZ"))
        assertThat(normalizer.flight(noTz)).isNull()
    }

    @Test fun `blank gate strings are treated as unknown`() = runTest {
        val dto = flights("flights_pr218_scheduled.json")[1].copy(gateOrigin = " ", baggageClaim = "-")
        val f = normalizer.flight(dto)!!
        assertThat(f.live.departureGate).isNull()
        assertThat(f.live.baggageBelt).isNull()
    }

    @Test fun `runway-only estimate is not mistaken for a delay`() = runTest {
        // Gate schedule 15:55, runway schedule 16:10; only a runway estimate (16:10) is known.
        val dto = flights("flights_pr218_scheduled.json")[0].copy(estimatedOut = null, estimatedOff = "2026-03-10T16:10:00Z", status = "Scheduled / Delayed")
        val f = normalizer.flight(dto)!!
        assertThat(f.live.departure.estimated).isEqualTo(Instant.parse("2026-03-10T15:55:00Z"))
        assertThat(f.live.status).isEqualTo(FlightStatus.SCHEDULED)
    }

    @Test fun `late arrival with on-time departure is not DELAYED`() = runTest {
        val dto = flights("flights_pr218_scheduled.json")[0].copy(estimatedIn = "2026-03-10T21:50:00Z", status = "Scheduled / Delayed")
        val f = normalizer.flight(dto)!!
        assertThat(f.live.status).isEqualTo(FlightStatus.SCHEDULED)
        assertThat(f.live.arrival.delay!!.toMinutes()).isEqualTo(30)
    }

    @Test fun `runway arrival estimate is shifted by scheduled taxi-in`() = runTest {
        // scheduled_on 21:10, scheduled_in 21:20 (10 min taxi); estimated_on 21:30 -> gate 21:40.
        val dto = flights("flights_pr218_scheduled.json")[0].copy(estimatedIn = null, estimatedOn = "2026-03-10T21:30:00Z")
        assertThat(normalizer.flight(dto)!!.live.arrival.estimated).isEqualTo(Instant.parse("2026-03-10T21:40:00Z"))
    }

    @Test fun `malformed timestamps are ignored`() {
        assertThat(AeroApiNormalizer.time("not-a-time")).isNull()
        assertThat(AeroApiNormalizer.time(null)).isNull()
    }
}
