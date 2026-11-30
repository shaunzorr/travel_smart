package dev.waypoint.core.domain.trips

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.Stay
import java.time.LocalTime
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

    private fun stay(name: String, checkIn: String, checkOut: String, zone: ZoneId = tyo, inTime: LocalTime? = null) = Stay(
        id = id++, tripId = 1, name = name, checkIn = LocalDate.parse(checkIn), checkOut = LocalDate.parse(checkOut),
        checkInTime = inTime, timeZone = zone, createdAt = Instant.EPOCH,
    )

    @Test fun `stays extend dates, count nights and cover the gap they explain`() {
        val hotel = stay("Gracery", "2026-12-10", "2026-12-14")
        val ryokan = stay("Ryokan", "2026-12-14", "2026-12-17")
        val after = stay("Beach", "2026-12-17", "2026-12-20", mnl)
        val s = TripSummaries.of(listOf(ceb, out, back), airports::get, Instant.parse("2026-12-01T00:00:00Z"), listOf(after, ryokan, hotel))
        assertThat(s.end).isEqualTo(LocalDate.of(2026, 12, 20))
        assertThat(s.days).isEqualTo(11)
        assertThat(s.stays).isEqualTo(3)
        assertThat(s.stayNights).isEqualTo(10)
        val (layover, tokyo) = s.gaps
        assertThat(layover.stayIds).isEmpty()
        assertThat(tokyo.stayIds).containsExactly(hotel.id, ryokan.id)
    }

    @Test fun `a trip of only stays has a phase and dates`() {
        val only = stay("Cabin", "2026-12-24", "2026-12-27", mnl)
        val before = TripSummaries.of(emptyList(), airports::get, Instant.parse("2026-12-01T00:00:00Z"), listOf(only))
        assertThat(before.phase).isEqualTo(TripPhase.UPCOMING)
        assertThat(before.days).isEqualTo(4)
        assertThat(TripSummaries.of(emptyList(), airports::get, Instant.parse("2026-12-25T00:00:00Z"), listOf(only)).phase).isEqualTo(TripPhase.IN_PROGRESS)
        assertThat(TripSummaries.of(emptyList(), airports::get, Instant.parse("2026-12-28T00:00:00Z"), listOf(only)).phase).isEqualTo(TripPhase.COMPLETED)
        assertThat(TripSummaries.of(emptyList(), airports::get).phase).isEqualTo(TripPhase.PLANNING)
    }

    @Test fun `trip is still in progress while the last stay runs past the last flight`() {
        val after = stay("Beach", "2026-12-17", "2026-12-20", mnl)
        val s = TripSummaries.of(listOf(ceb, out, back), airports::get, Instant.parse("2026-12-18T00:00:00Z"), listOf(after))
        assertThat(s.phase).isEqualTo(TripPhase.IN_PROGRESS)
    }

    @Test fun `timeline interleaves legs, ground time and stays`() {
        val hotel = stay("Gracery", "2026-12-10", "2026-12-17", inTime = LocalTime.of(14, 0)) // before the 16:40 landing
        val legs = listOf(ceb, out, back)
        val s = TripSummaries.of(legs, airports::get, Instant.parse("2026-12-01T00:00:00Z"), listOf(hotel))
        val entries = TripTimeline.build(legs, s, listOf(hotel))
        val shape = entries.map {
            when (it) {
                is TimelineEntry.Leg -> it.flight.origin.code + it.flight.destination.code
                is TimelineEntry.Ground -> "ground-" + it.gap.kind
                is TimelineEntry.Lodging -> "stay-" + it.stay.name
                is TimelineEntry.Booking -> "plan-" + it.plan.title
            }
        }
        // The NRT→HND change of airport stays visible; the stay comes after the flight that lands that day.
        assertThat(shape).containsExactly("CEBMNL", "ground-CONNECTION", "MNLNRT", "ground-OVERLAND", "stay-Gracery", "HNDMNL").inOrder()
        val sameAirport = leg("NRT", "MNL", "2026-12-17T01:00:00Z", "2026-12-17T05:30:00Z")
        val s2 = TripSummaries.of(listOf(out, sameAirport), airports::get, stays = listOf(hotel))
        assertThat(TripTimeline.build(listOf(out, sameAirport), s2, listOf(hotel)).none { it is TimelineEntry.Ground }).isTrue()
    }
}

class TripPlansTest {
    private val tyo = ZoneId.of("Asia/Tokyo")
    private fun plan(id: Long, day: String, time: String?, end: String? = null) = dev.waypoint.core.model.Plan(
        id = id, tripId = 1, kind = dev.waypoint.core.model.PlanKind.ACTIVITY, title = "p$id",
        startDate = LocalDate.parse(day), startTime = time?.let(java.time.LocalTime::parse), endDate = end?.let(LocalDate::parse),
        timeZone = tyo, createdAt = Instant.EPOCH,
    )

    @Test fun `plans extend dates and keep a plans-only trip in progress until the last ends`() {
        val tour = plan(1, "2026-12-12", "09:00")
        val car = plan(2, "2026-12-13", "10:00", end = "2026-12-16")
        val s = TripSummaries.of(emptyList(), { null }, Instant.parse("2026-12-14T00:00:00Z"), plans = listOf(tour, car))
        assertThat(s.start).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(s.end).isEqualTo(LocalDate.of(2026, 12, 16))
        assertThat(s.plans).isEqualTo(2)
        assertThat(s.phase).isEqualTo(TripPhase.IN_PROGRESS)
        assertThat(TripSummaries.of(emptyList(), { null }, Instant.parse("2026-12-20T00:00:00Z"), plans = listOf(tour, car)).phase).isEqualTo(TripPhase.COMPLETED)
    }

    @Test fun `timeline orders plans by start`() {
        val late = plan(1, "2026-12-12", "19:00"); val early = plan(2, "2026-12-12", "08:00")
        val s = TripSummaries.of(emptyList(), { null }, plans = listOf(late, early))
        val ids = TripTimeline.build(emptyList(), s, emptyList(), listOf(late, early)).map { (it as TimelineEntry.Booking).plan.id }
        assertThat(ids).containsExactly(2L, 1L).inOrder()
    }

    @Test fun `templates have no duplicate lines`() {
        PackingTemplate.entries.forEach { t -> assertThat(t.items.map { it.first.lowercase() }).containsNoDuplicates() }
    }
}
