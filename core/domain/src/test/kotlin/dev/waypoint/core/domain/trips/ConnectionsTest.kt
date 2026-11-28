package dev.waypoint.core.domain.trips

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

class ConnectionsTest {
    private val z = ZoneId.of("Asia/Manila")
    private fun ap(c: String) = AirportPoint(c, null, null, null, z)
    private var id = 1L

    private fun leg(from: String, to: String, dep: String, arr: String, status: FlightStatus = FlightStatus.SCHEDULED, arrEst: String? = null) = Flight(
        id = id++, ident = FlightIdent("5J", null, "$id"), localDepartureDate = LocalDate.of(2026, 3, 10),
        origin = ap(from), destination = ap(to),
        live = FlightLiveData(status, EventTimes(Instant.parse(dep)), EventTimes(Instant.parse(arr), arrEst?.let(Instant::parse))),
        createdAt = Instant.EPOCH,
    )

    @Test fun `finds a connection at the shared airport`() {
        val a = leg("CEB", "MNL", "2026-03-10T00:30:00Z", "2026-03-10T01:50:00Z")
        val b = leg("MNL", "PER", "2026-03-10T03:10:00Z", "2026-03-10T08:40:00Z")
        val c = Connections.find(listOf(b, a)).single()
        assertThat(c.airportCode).isEqualTo("MNL")
        assertThat(c.time).isEqualTo(Duration.ofMinutes(80))
        assertThat(c.isTight(Connections.DEFAULT_TIGHT)).isFalse()
    }

    @Test fun `delay makes it tight, then missed`() {
        val b = leg("MNL", "PER", "2026-03-10T03:10:00Z", "2026-03-10T08:40:00Z")
        val tight = leg("CEB", "MNL", "2026-03-10T00:30:00Z", "2026-03-10T01:50:00Z", arrEst = "2026-03-10T02:40:00Z")
        assertThat(Connections.find(listOf(tight, b)).single().isTight(Connections.DEFAULT_TIGHT)).isTrue()
        val missed = leg("CEB", "MNL", "2026-03-10T00:30:00Z", "2026-03-10T01:50:00Z", arrEst = "2026-03-10T03:30:00Z")
        assertThat(Connections.find(listOf(missed, b)).single().isMissed).isTrue()
    }

    @Test fun `different airport or long gap is not a connection`() {
        val a = leg("CEB", "MNL", "2026-03-10T00:30:00Z", "2026-03-10T01:50:00Z")
        assertThat(Connections.find(listOf(a, leg("CRK", "PER", "2026-03-10T03:10:00Z", "2026-03-10T08:40:00Z")))).isEmpty()
        assertThat(Connections.find(listOf(a, leg("MNL", "PER", "2026-03-12T03:10:00Z", "2026-03-12T08:40:00Z")))).isEmpty()
    }

    @Test fun `cancelled legs are ignored`() {
        val a = leg("CEB", "MNL", "2026-03-10T00:30:00Z", "2026-03-10T01:50:00Z", status = FlightStatus.CANCELLED)
        assertThat(Connections.find(listOf(a, leg("MNL", "PER", "2026-03-10T03:10:00Z", "2026-03-10T08:40:00Z")))).isEmpty()
    }

    @Test fun `became tight fires once on the crossing`() {
        val t = Duration.ofMinutes(60)
        assertThat(Connections.becameTight(Duration.ofMinutes(80), Duration.ofMinutes(50), t)).isTrue()
        assertThat(Connections.becameTight(Duration.ofMinutes(50), Duration.ofMinutes(40), t)).isFalse()
        assertThat(Connections.becameTight(null, Duration.ofMinutes(40), t)).isTrue()
        assertThat(Connections.becameTight(Duration.ofMinutes(50), Duration.ofMinutes(70), t)).isFalse()
    }
}

class LegChainsTest {
    private data class L(val from: String, val to: String)

    @Test fun `orders a chain regardless of input order`() {
        val c = LegChains.chain(listOf(L("MNL", "PER"), L("CEB", "MNL")), L::from, L::to)!!
        assertThat(c).containsExactly(L("CEB", "MNL"), L("MNL", "PER")).inOrder()
        assertThat(LegChains.tripName(c, "5J241", L::from, L::to)).isEqualTo("5J241 CEB → PER")
    }

    @Test fun `three legs`() {
        val c = LegChains.chain(listOf(L("B", "C"), L("C", "D"), L("A", "B")), L::from, L::to)!!
        assertThat(c.map { it.from }).containsExactly("A", "B", "C").inOrder()
    }

    @Test fun `non-chaining legs or a single leg are not a chain`() {
        assertThat(LegChains.chain(listOf(L("A", "B"), L("C", "D")), L::from, L::to)).isNull()
        assertThat(LegChains.chain(listOf(L("A", "B")), L::from, L::to)).isNull()
        // Two departures from the same airport (e.g. same number on two days) isn't a chain.
        assertThat(LegChains.chain(listOf(L("A", "B"), L("A", "B")), L::from, L::to)).isNull()
    }
}
