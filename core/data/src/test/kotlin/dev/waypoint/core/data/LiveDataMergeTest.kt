package dev.waypoint.core.data

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.data.refresh.LiveDataMerge
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.InboundFlight
import java.time.Instant
import org.junit.Test

class LiveDataMergeTest {
    private val dep = Instant.parse("2026-03-10T15:55:00Z")
    private val arr = Instant.parse("2026-03-10T21:20:00Z")
    private val inbound = InboundFlight("PR217", "IN1", "MNL", "Manila", FlightStatus.EN_ROUTE, EventTimes(null), EventTimes(dep))

    private val old = FlightLiveData(
        status = FlightStatus.SCHEDULED,
        departure = EventTimes(dep, dep),
        arrival = EventTimes(arr, arr),
        departureGate = "52",
        departureTerminal = "1",
        registration = "RP-C9930",
        aircraftType = "A321",
        inbound = inbound,
    )

    @Test fun `fresh nulls do not blank known values`() {
        val fresh = FlightLiveData(FlightStatus.DELAYED, EventTimes(dep, dep.plusSeconds(1800)), EventTimes(arr))
        val m = LiveDataMerge.merge(old, fresh, scheduleOnly = false, freshInbound = null, inboundFetched = false, inboundProviderFlightId = "IN1")
        assertThat(m.departureGate).isEqualTo("52")
        assertThat(m.registration).isEqualTo("RP-C9930")
        assertThat(m.status).isEqualTo(FlightStatus.DELAYED)
        assertThat(m.departure.estimated).isEqualTo(dep.plusSeconds(1800))
        assertThat(m.inbound).isEqualTo(inbound)
    }

    @Test fun `schedule-only result changes timetable only`() {
        val fresh = FlightLiveData(FlightStatus.SCHEDULED, EventTimes(dep.plusSeconds(600)), EventTimes(arr.plusSeconds(600)), aircraftType = "A20N")
        val m = LiveDataMerge.merge(old, fresh, scheduleOnly = true, freshInbound = null, inboundFetched = false, inboundProviderFlightId = null)
        assertThat(m.departure.scheduled).isEqualTo(dep.plusSeconds(600))
        assertThat(m.departure.estimated).isEqualTo(dep) // untouched
        assertThat(m.departureGate).isEqualTo("52")
        assertThat(m.aircraftType).isEqualTo("A20N")
    }

    @Test fun `inbound swap to an unfetched leg drops stale inbound`() {
        val fresh = old.copy(inbound = null)
        val m = LiveDataMerge.merge(old, fresh, scheduleOnly = false, freshInbound = null, inboundFetched = false, inboundProviderFlightId = "IN2")
        assertThat(m.inbound).isNull()
    }

    @Test fun `fetched inbound replaces old`() {
        val newer = inbound.copy(status = FlightStatus.ARRIVED)
        val m = LiveDataMerge.merge(old, old.copy(inbound = null), false, newer, true, "IN1")
        assertThat(m.inbound!!.status).isEqualTo(FlightStatus.ARRIVED)
    }
}
