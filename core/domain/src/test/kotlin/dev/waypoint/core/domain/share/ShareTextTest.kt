package dev.waypoint.core.domain.share

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class ShareTextTest {
    private val per = AirportPoint("PER", "YPPH", "Perth Airport", "Perth", ZoneId.of("Australia/Perth"))
    private val mnl = AirportPoint("MNL", "RPLL", "NAIA", "Manila", ZoneId.of("Asia/Manila"))
    private val dep = Instant.parse("2026-03-10T15:55:00Z")
    private val arr = Instant.parse("2026-03-10T21:20:00Z")

    private fun f(live: FlightLiveData) = Flight(
        ident = FlightIdent("PR", null, "218"), localDepartureDate = LocalDate.of(2026, 3, 10),
        origin = per, destination = mnl, live = live, createdAt = dep,
    )

    @Test fun `delayed before departure`() {
        val s = ShareText.build(
            f(FlightLiveData(FlightStatus.DELAYED, EventTimes(dep, dep.plusSeconds(35 * 60)), EventTimes(arr, arr.plusSeconds(30 * 60)), departureGate = "52", departureTerminal = "1")),
            use24Hour = false,
        )
        assertThat(s).isEqualTo("PR218 delayed 35m · departs 12:30 AM Perth time from gate 52, Terminal 1. Lands 5:50 AM in Manila.")
    }

    @Test fun `on time without gate`() {
        val s = ShareText.build(f(FlightLiveData(FlightStatus.SCHEDULED, EventTimes(dep), EventTimes(arr), departureTerminal = "1")), use24Hour = true)
        assertThat(s).isEqualTo("PR218 on time · departs 23:55 Perth time from Terminal 1. Lands 05:20 in Manila.")
    }

    @Test fun `in the air`() {
        val s = ShareText.build(f(FlightLiveData(FlightStatus.EN_ROUTE, EventTimes(dep, actual = dep), EventTimes(arr, arr.plusSeconds(25 * 60)), arrivalTerminal = "3")), false)
        assertThat(s).isEqualTo("PR218 is in the air from Perth, landing 5:45 AM in Manila (25m late), Terminal 3.")
    }

    @Test fun landed() {
        val s = ShareText.build(f(FlightLiveData(FlightStatus.ARRIVED, EventTimes(dep, actual = dep), EventTimes(arr, actual = arr.plusSeconds(8 * 60)), arrivalTerminal = "1", baggageBelt = "7")), false)
        assertThat(s).isEqualTo("PR218 landed in Manila at 5:28 AM (8m late), Terminal 1, bags on belt 7.")
    }

    @Test fun cancelled() {
        assertThat(ShareText.build(f(FlightLiveData(FlightStatus.CANCELLED, EventTimes(dep), EventTimes(arr))), false))
            .isEqualTo("PR218 PER→MNL has been cancelled.")
    }
}
