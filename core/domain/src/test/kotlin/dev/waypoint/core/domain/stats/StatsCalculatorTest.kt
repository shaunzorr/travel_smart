package dev.waypoint.core.domain.stats

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.SeatType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Test

class StatsCalculatorTest {
    private val airports = listOf(
        Airport("PER", "YPPH", "Perth", "Perth", "AU", -31.9403, 115.9669, ZoneId.of("Australia/Perth")),
        Airport("MNL", "RPLL", "Manila", "Manila", "PH", 14.5086, 121.0194, ZoneId.of("Asia/Manila")),
        Airport("SIN", "WSSS", "Changi", "Singapore", "SG", 1.3502, 103.9940, ZoneId.of("Asia/Singapore")),
        Airport("SYD", "YSSY", "Sydney", "Sydney", "AU", -33.9461, 151.1772, ZoneId.of("Australia/Sydney")),
    ).associateBy { it.code }
    private val lookup: (String) -> Airport? = { airports[it] }
    private val now = Instant.parse("2026-12-01T00:00:00Z")

    private var nextId = 1L

    private fun flight(
        from: String,
        to: String,
        dep: String?,
        arr: String?,
        actualArr: String? = null,
        ident: String? = "PR218",
        type: String? = "A321",
        reg: String? = null,
        historical: Boolean = true,
        status: FlightStatus = FlightStatus.ARRIVED,
        date: LocalDate? = null,
        seat: String? = null,
        seatType: SeatType = SeatType.UNKNOWN,
        cabin: CabinClass = CabinClass.UNKNOWN,
    ): FlightWithBooking {
        val o = airports.getValue(from)
        val d = airports.getValue(to)
        val depI = dep?.let(Instant::parse)
        val id = nextId++
        val f = Flight(
            id = id,
            ident = ident?.let { FlightIdent(it.take(2), null, it.drop(2)) },
            localDepartureDate = date ?: depI!!.atZone(o.timeZone).toLocalDate(),
            origin = o.toPoint(),
            destination = d.toPoint(),
            live = FlightLiveData(
                status = status,
                departure = EventTimes(depI),
                arrival = EventTimes(arr?.let(Instant::parse), actual = actualArr?.let(Instant::parse)),
                aircraftType = type,
                registration = reg,
            ),
            isHistorical = historical,
            createdAt = now,
        )
        val booking = if (seat != null || cabin != CabinClass.UNKNOWN) Booking(id, seat = seat, seatType = seatType, cabinClass = cabin) else null
        return FlightWithBooking(f, booking)
    }

    @Test fun `totals, distance comparisons and airports`() {
        val items = listOf(
            flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z", reg = "RP-C9930"),
            flight("MNL", "PER", "2026-03-20T09:30:00Z", "2026-03-20T14:30:00Z", ident = "PR217", reg = "RP-C9930"),
            flight("PER", "SIN", "2025-07-01T01:00:00Z", "2025-07-01T06:30:00Z", ident = "SQ216", type = "A359"),
        )
        val s = StatsCalculator.compute(items, lookup, now = now)
        assertThat(s.flights).isEqualTo(3)
        assertThat(s.airports).isEqualTo(3)
        assertThat(s.countries).isEqualTo(3)
        assertThat(s.airlines).isEqualTo(2)
        assertThat(s.aircraftTypes).isEqualTo(2)
        assertThat(s.distanceKm).isWithin(60.0).of(5190.0 * 2 + 3910.0)
        assertThat(s.timesAroundEarth).isWithin(0.01).of(s.distanceKm / 40_075.0)
        assertThat(s.percentToMoon).isWithin(0.01).of(s.distanceKm / 384_400.0 * 100)
        assertThat(s.airborne).isEqualTo(Duration.ofMinutes(325 + 300 + 330))
        assertThat(s.topRoutes.first()).isEqualTo(Ranked("MNL–PER", 2))
        assertThat(s.topAirports.first()).isEqualTo(Ranked("PER", 3))
        assertThat(s.repeatRegistrations).containsExactly(Ranked("RP-C9930", 2))
        assertThat(s.longestByDistance!!.route).isAnyOf("PER→MNL", "MNL→PER")
        assertThat(s.shortestByDistance!!.route).isEqualTo("PER→SIN")
        assertThat(s.flightsPerYear).containsExactly(2025, 1, 2026, 2)
        assertThat(s.busiestMonth).isEqualTo(Ranked(YearMonth.of(2026, 3), 2))
    }

    @Test fun `date range filter`() {
        val items = listOf(
            flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z"),
            flight("PER", "SIN", "2025-07-01T01:00:00Z", "2025-07-01T06:30:00Z"),
        )
        assertThat(StatsCalculator.compute(items, lookup, DateRange.year(2025), now).flights).isEqualTo(1)
        assertThat(StatsCalculator.compute(items, lookup, DateRange.year(2024), now).flights).isEqualTo(0)
    }

    @Test fun `cancelled and future flights do not count`() {
        val items = listOf(
            flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z", status = FlightStatus.CANCELLED, historical = false),
            flight("PER", "MNL", "2027-03-10T15:55:00Z", "2027-03-10T21:20:00Z", status = FlightStatus.SCHEDULED, historical = false),
            flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z", status = FlightStatus.ARRIVED, historical = false),
        )
        assertThat(StatsCalculator.compute(items, lookup, now = now).flights).isEqualTo(1)
    }

    @Test fun `missing times are estimated from distance`() {
        val f = flight("PER", "MNL", dep = null, arr = null, date = LocalDate.of(2019, 5, 1))
        val s = StatsCalculator.compute(listOf(f), lookup, now = now)
        assertThat(s.estimatedDurations).isEqualTo(1)
        // ~5190 km / 800 km/h = 6.5 h + 30 min
        assertThat(s.airborne.toMinutes()).isIn(com.google.common.collect.Range.closed(410L, 430L))
    }

    @Test fun `no flight number still counts, airline unknown`() {
        val s = StatsCalculator.compute(listOf(flight("PER", "SIN", "2025-07-01T01:00:00Z", "2025-07-01T06:30:00Z", ident = null)), lookup, now = now)
        assertThat(s.flights).isEqualTo(1)
        assertThat(s.airlines).isEqualTo(0)
    }

    @Test fun `delay stats use arrival delay and 15 minute on-time rule`() {
        val items = listOf(
            flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z", actualArr = "2026-03-10T21:30:00Z"), // +10
            flight("MNL", "PER", "2026-03-20T09:30:00Z", "2026-03-20T14:30:00Z", actualArr = "2026-03-20T15:40:00Z", ident = "PR217"), // +70
            flight("PER", "SIN", "2025-07-01T01:00:00Z", "2025-07-01T06:30:00Z", actualArr = "2025-07-01T06:10:00Z", ident = "SQ216"), // early → 0
            flight("PER", "SYD", "2025-08-01T01:00:00Z", "2025-08-01T05:00:00Z"), // no actual → excluded
        )
        val d = StatsCalculator.compute(items, lookup, now = now).delays
        assertThat(d.flightsWithData).isEqualTo(3)
        assertThat(d.totalMinutes).isEqualTo(80)
        assertThat(d.onTimePercent).isWithin(0.01).of(200.0 / 3)
        assertThat(d.worst!!.arrivalDelayMinutes).isEqualTo(70)
        assertThat(d.averageByAirline.first()).isEqualTo("PR" to 40.0)
    }

    @Test fun `seat habits`() {
        val items = listOf(
            flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z", seat = "23A", seatType = SeatType.WINDOW, cabin = CabinClass.ECONOMY),
            flight("MNL", "PER", "2026-03-20T09:30:00Z", "2026-03-20T14:30:00Z", seat = "23F", seatType = SeatType.WINDOW, cabin = CabinClass.ECONOMY),
            flight("PER", "SIN", "2025-07-01T01:00:00Z", "2025-07-01T06:30:00Z", seat = "4C", seatType = SeatType.AISLE, cabin = CabinClass.BUSINESS),
        )
        val s = StatsCalculator.compute(items, lookup, now = now).seats
        assertThat(s.byType).containsExactly(SeatType.WINDOW, 2, SeatType.AISLE, 1)
        assertThat(s.byCabin).containsExactly(CabinClass.ECONOMY, 2, CabinClass.BUSINESS, 1)
        assertThat(s.favouriteRow).isEqualTo(23)
    }

    @Test fun `time zones, night flights and red-eyes`() {
        // PER 23:55 -> MNL 05:20 next morning, 5h25: night + red-eye, 0 zones.
        val redEye = flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z")
        // PER 09:00 -> SYD 15:20 local (July, +2h): day flight, 2 zones.
        val day = flight("PER", "SYD", "2026-07-01T01:00:00Z", "2026-07-01T05:20:00Z")
        val s = StatsCalculator.compute(listOf(redEye, day), lookup, now = now)
        assertThat(s.nightFlights).isEqualTo(1)
        assertThat(s.redEyes).isEqualTo(1)
        assertThat(s.timeZonesCrossed).isEqualTo(2)
    }

    @Test fun `operating carrier wins for airline counts`() {
        val f = flight("PER", "MNL", "2026-03-10T15:55:00Z", "2026-03-10T21:20:00Z", ident = "QF4218")
        val withOp = f.copy(flight = f.flight.copy(operatingIdent = "PR218"))
        assertThat(StatsCalculator.airlineOf(withOp.flight)).isEqualTo("PR")
    }

    @Test fun `empty input`() {
        val s = StatsCalculator.compute(emptyList(), lookup, now = now)
        assertThat(s.flights).isEqualTo(0)
        assertThat(s.delays.onTimePercent).isEqualTo(0.0)
        assertThat(s.longestByDistance).isNull()
        assertThat(s.busiestMonth).isNull()
    }
}
