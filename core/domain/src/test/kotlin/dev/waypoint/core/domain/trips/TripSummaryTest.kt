package dev.waypoint.core.domain.trips

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.Airport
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

class TripSummaryTest {
    private val mnl = ZoneId.of("Asia/Manila")
    private val tyo = ZoneId.of("Asia/Tokyo")
    private val airports = mapOf(
        "MNL" to Airport("MNL", null, "Ninoy Aquino", "Manila", "PH", 14.5086, 121.0198, mnl),
        "CEB" to Airport("CEB", null, "Mactan-Cebu", "Cebu", "PH", 10.3075, 123.9794, mnl),
        "NRT" to Airport("NRT", null, "Narita", "Tokyo", "JP", 35.7647, 140.3864, tyo),
        "HND" to Airport("HND", null, "Haneda", "Tokyo", "JP", 35.5523, 139.7798, tyo),
    )
    private fun ap(c: String) = airports.getValue(c).toPoint()
    private var id = 1L

    private fun leg(from: String, to: String, dep: String, arr: String, status: FlightStatus = FlightStatus.SCHEDULED) = Flight(
        id = id++, ident = FlightIdent("PR", null, "$id"),
        localDepartureDate = Instant.parse(dep).atZone(ap(from).timeZone).toLocalDate(),
        origin = ap(from), destination = ap(to),
        live = FlightLiveData(status, EventTimes(Instant.parse(dep)), EventTimes(Instant.parse(arr))),
        createdAt = Instant.EPOCH,
    )

    private val ceb = leg("CEB", "MNL", "2026-12-10T00:30:00Z", "2026-12-10T01:50:00Z")
    private val out = leg("MNL", "NRT", "2026-12-10T03:30:00Z", "2026-12-10T07:40:00Z")
    private val back = leg("HND", "MNL", "2026-12-17T01:00:00Z", "2026-12-17T05:30:00Z")

    @Test fun `rolls up dates, route, countries and distance`() {
        val s = TripSummaries.of(listOf(back, out, ceb), airports::get, now = Instant.parse("2026-12-01T00:00:00Z"))
        assertThat(s.legs).isEqualTo(3)
        assertThat(s.start).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(s.end).isEqualTo(LocalDate.of(2026, 12, 17))
        assertThat(s.days).isEqualTo(8)
        assertThat(s.airportCodes).containsExactly("CEB", "MNL", "NRT", "HND", "MNL").inOrder()
        assertThat(s.countryCodes).containsExactly("PH", "JP")
        assertThat(s.distanceKm).isWithin(150.0).of(560.0 + 3000.0 + 2990.0)
        assertThat(s.airborne).isEqualTo(Duration.ofMinutes(80 + 250 + 270))
        assertThat(s.phase).isEqualTo(TripPhase.UPCOMING)
        assertThat(s.nextLegId).isEqualTo(ceb.id)
    }

    @Test fun `classifies the gaps between legs`() {
        val s = TripSummaries.of(listOf(ceb, out, back), airports::get, now = Instant.parse("2026-12-01T00:00:00Z"))
        val (layover, stay) = s.gaps
        assertThat(layover.kind).isEqualTo(GapKind.CONNECTION)
        assertThat(layover.duration).isEqualTo(Duration.ofMinutes(100))
        assertThat(layover.nights).isEqualTo(0)
        // Landed NRT, left from HND a week later: different airport → overland, 7 nights in Tokyo.
        assertThat(stay.kind).isEqualTo(GapKind.OVERLAND)
        assertThat(stay.nights).isEqualTo(7)
        val sameAirportStay = TripSummaries.of(listOf(out, leg("NRT", "MNL", "2026-12-17T01:00:00Z", "2026-12-17T05:30:00Z")), airports::get)
        assertThat(sameAirportStay.gaps.single().kind).isEqualTo(GapKind.STAY)
    }

    @Test fun `phase follows the clock and the legs`() {
        val legs = listOf(ceb, out, back)
        assertThat(TripSummaries.of(legs, airports::get, Instant.parse("2026-12-12T00:00:00Z")).let { it.phase to it.nextLegId })
            .isEqualTo(TripPhase.IN_PROGRESS to back.id)
        assertThat(TripSummaries.of(legs, airports::get, Instant.parse("2026-12-20T00:00:00Z")).let { it.phase to it.nextLegId })
            .isEqualTo(TripPhase.COMPLETED to null)
    }

    @Test fun `cancelled legs are listed but not counted`() {
        val cancelled = leg("MNL", "NRT", "2026-12-10T03:30:00Z", "2026-12-10T07:40:00Z", FlightStatus.CANCELLED)
        val s = TripSummaries.of(listOf(ceb, cancelled), airports::get, Instant.parse("2026-12-01T00:00:00Z"))
        assertThat(s.legs).isEqualTo(2)
        assertThat(s.cancelledLegs).isEqualTo(1)
        assertThat(s.airportCodes).containsExactly("CEB", "MNL").inOrder()
        assertThat(TripSummaries.of(listOf(cancelled), airports::get).phase).isEqualTo(TripPhase.EMPTY)
    }

    @Test fun `suggests a name`() {
        assertThat(TripSummaries.suggestName(listOf(out, back))).isEqualTo("Tokyo")
        assertThat(TripSummaries.suggestName(listOf(ceb, out))).isEqualTo("Cebu → Tokyo")
    }
}
