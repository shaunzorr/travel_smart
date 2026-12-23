package dev.waypoint.core.domain.passport

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.stats.DateRange
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class PassportStampsTest {
    private val mnl = ZoneId.of("Asia/Manila"); private val tyo = ZoneId.of("Asia/Tokyo"); private val per = ZoneId.of("Australia/Perth")
    private val airports = mapOf(
        "MNL" to Airport("MNL", null, "NAIA", "Manila", "PH", 14.5, 121.0, mnl),
        "CEB" to Airport("CEB", null, "Mactan", "Cebu", "PH", 10.3, 123.9, mnl),
        "NRT" to Airport("NRT", null, "Narita", "Tokyo", "JP", 35.7, 140.3, tyo),
        "PER" to Airport("PER", null, "Perth", "Perth", "AU", -31.9, 115.9, per),
    )
    private var id = 1L
    private fun f(from: String, to: String, dep: String, arr: String, status: FlightStatus = FlightStatus.ARRIVED, diverted: String? = null): Flight {
        val o = airports.getValue(from); val d = airports.getValue(to)
        return Flight(
            id = id++, ident = FlightIdent("PR", null, "$id"), localDepartureDate = Instant.parse(dep).atZone(o.timeZone).toLocalDate(),
            origin = o.toPoint(), destination = d.toPoint(),
            live = FlightLiveData(status, EventTimes(Instant.parse(dep)), EventTimes(Instant.parse(arr)), divertedTo = diverted),
            createdAt = Instant.EPOCH,
        )
    }

    @Test fun `stamps every border crossing, none for domestic, home counts on return`() {
        val p = PassportStamps.build(
            listOf(
                f("NRT", "MNL", "2026-12-17T01:00:00Z", "2026-12-17T05:30:00Z"),
                f("MNL", "CEB", "2026-12-08T01:00:00Z", "2026-12-08T02:20:00Z"),
                f("MNL", "NRT", "2026-12-10T03:30:00Z", "2026-12-10T07:40:00Z"),
            ),
            airports::get,
        )
        assertThat(p.stamps.map { it.countryCode to it.date }).containsExactly(
            "JP" to LocalDate.of(2026, 12, 10),
            "PH" to LocalDate.of(2026, 12, 17),
        ).inOrder()
        assertThat(p.stamps.first().countryName).isEqualTo("Japan")
        assertThat(p.stamps.first().airportCode).isEqualTo("NRT")
        assertThat(p.countries).isEqualTo(2)
    }

    @Test fun `entry date is the local arrival date`() {
        // Leaves Perth 23:55 on the 28th, lands Manila 05:20 on the 29th local.
        val s = PassportStamps.build(listOf(f("PER", "MNL", "2026-11-28T15:55:00Z", "2026-11-28T21:20:00Z")), airports::get).stamps.single()
        assertThat(s.date).isEqualTo(LocalDate.of(2026, 11, 29))
    }

    @Test fun `cancelled, diverted and unknown-airport flights do not stamp, and range filters by entry date`() {
        val cancelled = f("MNL", "NRT", "2026-12-10T03:30:00Z", "2026-12-10T07:40:00Z", FlightStatus.CANCELLED)
        val diverted = f("MNL", "NRT", "2026-12-11T03:30:00Z", "2026-12-11T07:40:00Z", diverted = "KIX")
        val lastYear = f("MNL", "PER", "2025-08-01T14:00:00Z", "2025-08-01T19:30:00Z")
        val thisYear = f("PER", "MNL", "2026-08-12T02:00:00Z", "2026-08-12T07:45:00Z")
        val all = listOf(cancelled, diverted, lastYear, thisYear)
        assertThat(PassportStamps.build(all, airports::get).stamps).hasSize(2)
        assertThat(PassportStamps.build(all, airports::get, DateRange.year(2026)).stamps.map { it.countryCode }).containsExactly("PH")
        assertThat(PassportStamps.build(all, { if (it == "PER") null else airports[it] }).stamps).isEmpty()
    }

    @Test fun `country names fall back to the code`() {
        assertThat(PassportStamps.countryName("AU")).isEqualTo("Australia")
        assertThat(PassportStamps.countryName("XQ")).isEqualTo("XQ")
    }
}
