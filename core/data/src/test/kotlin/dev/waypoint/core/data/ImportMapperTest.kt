package dev.waypoint.core.data

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.data.importer.ImportMapper
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.StayKind
import dev.waypoint.data.ai.ExtractedFlight
import dev.waypoint.data.ai.ExtractedItinerary
import dev.waypoint.data.ai.ExtractedPlan
import dev.waypoint.data.ai.ExtractedStay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class ImportMapperTest {
    private val mnl = ZoneId.of("Asia/Manila"); private val tyo = ZoneId.of("Asia/Tokyo"); private val syd = ZoneId.of("Australia/Sydney")
    private val airports = mapOf(
        "MNL" to Airport("MNL", "RPLL", "Ninoy Aquino", "Manila", "PH", 14.5, 121.0, mnl),
        "NRT" to Airport("NRT", "RJAA", "Narita", "Tokyo", "JP", 35.7, 140.3, tyo),
        "SYD" to Airport("SYD", "YSSY", "Sydney", "Sydney", "AU", -33.9, 151.1, syd),
    )
    private val now = Instant.parse("2026-12-01T00:00:00Z")
    private fun map(ex: ExtractedItinerary) = ImportMapper.map(ex, airports::get, now, ZoneId.of("UTC"))

    @Test fun `flight times are local to each airport and an overnight arrival moves to the next day`() {
        val d = map(ExtractedItinerary(flights = listOf(
            ExtractedFlight("PR", "0212", "2026-12-10", "mnl", "SYD", "21:50", null, "09:15", "abc123", "23a", "BUSINESS"),
        )))
        val f = d.flights.single()
        assertThat(f.ident?.display).isEqualTo("PR212")
        assertThat(f.departure).isEqualTo(LocalDate.of(2026, 12, 10).atTime(21, 50).atZone(mnl).toInstant())
        assertThat(f.arrival).isEqualTo(LocalDate.of(2026, 12, 11).atTime(9, 15).atZone(syd).toInstant())
        assertThat(f.booking?.bookingReference).isEqualTo("ABC123")
        assertThat(f.booking?.seat).isEqualTo("23A")
        assertThat(f.booking?.cabinClass).isEqualTo(CabinClass.BUSINESS)
    }

    @Test fun `empty strings from Claude mean not stated`() {
        val d = map(ExtractedItinerary(
            tripName = "", notes = "",
            flights = listOf(ExtractedFlight("PR", "428", "2026-12-10", "MNL", "NRT", "21:30", "", "02:40", "", "", "UNKNOWN")),
            stays = listOf(ExtractedStay("HOTEL", "Gracery", address = "", city = "", timeZone = "", checkIn = "2026-12-11", checkOut = "2026-12-14", checkInTime = "", confirmation = "")),
        ))
        val f = d.flights.single()
        assertThat(f.booking).isNull()
        assertThat(f.arrival).isEqualTo(LocalDate.of(2026, 12, 11).atTime(2, 40).atZone(tyo).toInstant()) // blank arrival date: overnight rule still applies
        val s = d.stays.single()
        assertThat(s.address).isNull(); assertThat(s.confirmation).isNull(); assertThat(s.checkInTime).isNull()
        assertThat(s.timeZone).isEqualTo(tyo) // blank zone falls back to the landing city
        assertThat(d.notes).isNull()
        assertThat(d.tripName).isEqualTo("Tokyo")
    }

    @Test fun `bad items are skipped and listed, the rest survive`() {
        val d = map(ExtractedItinerary(
            flights = listOf(ExtractedFlight("XX", "1", "2026-12-10", "MNL", "QQQ"), ExtractedFlight("PR", "428", "2026-12-10", "MNL", "NRT")),
            stays = listOf(ExtractedStay("HOTEL", "Broken", checkIn = "soon", checkOut = "later")),
        ))
        assertThat(d.flights.map { it.label }).containsExactly("PR428")
        assertThat(d.skipped).hasSize(2)
        assertThat(d.skipped.first()).contains("QQQ")
    }

    @Test fun `stay and plan zones come from the stated zone, else the landing city, else the last arrival`() {
        val d = map(ExtractedItinerary(
            flights = listOf(ExtractedFlight("PR", "428", "2026-12-10", "MNL", "NRT", "11:30", null, "16:40")),
            stays = listOf(
                ExtractedStay("RENTAL", "Loft", city = "Tokyo", checkIn = "2026-12-10", checkOut = "2026-12-14", checkInTime = "16:00"),
                ExtractedStay("weird", "Ryokan", timeZone = "Asia/Tokyo", checkIn = "2026-12-14", checkOut = "2026-12-17"),
            ),
            plans = listOf(ExtractedPlan("TRAIN", "Shinkansen", "2026-12-12", "08:30", endDate = "2026-12-11")),
        ))
        assertThat(d.stays.map { it.timeZone }).containsExactly(tyo, tyo)
        assertThat(d.stays[0].checkInTime).isEqualTo(LocalTime.of(16, 0))
        assertThat(d.stays[1].kind).isEqualTo(StayKind.OTHER) // unknown kind falls back, not dropped
        assertThat(d.plans.single().timeZone).isEqualTo(tyo)
        assertThat(d.plans.single().endDate).isNull() // end before start is discarded
        assertThat(d.tripName).isEqualTo("Tokyo")
    }
}
