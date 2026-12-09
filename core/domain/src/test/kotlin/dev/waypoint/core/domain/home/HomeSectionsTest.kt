package dev.waypoint.core.domain.home

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class HomeSectionsTest {
    private val z = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2026-12-10T12:00:00Z")
    private var id = 1L
    private fun f(dep: Instant, arr: Instant, status: FlightStatus = FlightStatus.SCHEDULED, landed: Boolean = false, historical: Boolean = false) = Flight(
        id = id++, ident = FlightIdent("PR", null, "$id"), localDepartureDate = dep.atZone(z).toLocalDate(),
        origin = AirportPoint("MNL", null, null, null, z), destination = AirportPoint("CEB", null, null, null, z),
        live = FlightLiveData(status, EventTimes(dep), EventTimes(arr, actual = if (landed) arr else null)),
        isHistorical = historical, createdAt = Instant.EPOCH,
    )
    private fun h(n: Long) = Duration.ofHours(n)

    @Test fun `landed flights stay on home for 24 hours, then only in history`() {
        val flying = f(now - h(1), now + h(1), FlightStatus.EN_ROUTE)
        val justLanded = f(now - h(5), now - h(3), FlightStatus.ARRIVED, landed = true)
        val yesterday = f(now - h(28), now - h(25), FlightStatus.ARRIVED, landed = true)
        val tomorrow = f(now + h(20), now + h(22))
        val logged = f(now - h(500), now - h(498), FlightStatus.ARRIVED, landed = true, historical = true)
        val s = HomeSections.split(listOf(yesterday, tomorrow, justLanded, flying, logged), now) { it }
        assertThat(s.upcoming).containsExactly(flying, tomorrow).inOrder()
        assertThat(s.recent).containsExactly(justLanded)
        assertThat(s.pastCount).isEqualTo(2)
    }

    @Test fun `no landing reported still counts once the expected arrival has passed`() {
        val stale = f(now - h(30), now - h(27)) // tracking stopped, never marked landed
        val heldAtGate = f(now - h(1), now + h(1))
        val s = HomeSections.split(listOf(stale, heldAtGate), now) { it }
        assertThat(s.upcoming).containsExactly(heldAtGate)
        assertThat(s.pastCount).isEqualTo(1)
    }

    @Test fun `cancelled flights leave home 24 hours after their departure time`() {
        val cancelledToday = f(now - h(2), now + h(1), FlightStatus.CANCELLED)
        val cancelledFuture = f(now + h(30), now + h(32), FlightStatus.CANCELLED)
        val cancelledOld = f(now - h(30), now - h(28), FlightStatus.CANCELLED)
        val s = HomeSections.split(listOf(cancelledToday, cancelledFuture, cancelledOld), now) { it }
        assertThat(s.upcoming).containsExactly(cancelledFuture)
        assertThat(s.recent).containsExactly(cancelledToday)
        assertThat(s.pastCount).isEqualTo(1)
    }

    @Test fun `a flight with no times moves on two days after its date`() {
        val noTimes = Flight(
            id = 99, ident = FlightIdent("PR", null, "1"), localDepartureDate = LocalDate.of(2026, 12, 7),
            origin = AirportPoint("MNL", null, null, null, z), destination = AirportPoint("CEB", null, null, null, z),
            live = FlightLiveData(FlightStatus.SCHEDULED, EventTimes(null), EventTimes(null)), createdAt = Instant.EPOCH,
        )
        assertThat(HomeSections.finishedAt(noTimes, now)).isNotNull()
        assertThat(HomeSections.finishedAt(noTimes.copy(localDepartureDate = LocalDate.of(2026, 12, 10)), now)).isNull()
    }
}
