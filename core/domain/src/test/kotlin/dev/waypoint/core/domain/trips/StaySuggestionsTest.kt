package dev.waypoint.core.domain.trips

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.Stay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class StaySuggestionsTest {
    private val mnl = ZoneId.of("Asia/Manila"); private val tyo = ZoneId.of("Asia/Tokyo")
    private fun ap(c: String, city: String, z: ZoneId) = AirportPoint(c, null, null, city, z)
    private var id = 1L
    private fun leg(from: AirportPoint, to: AirportPoint, dep: String, arr: String) = Flight(
        id = id++, ident = FlightIdent("PR", null, "1"), localDepartureDate = Instant.parse(dep).atZone(from.timeZone).toLocalDate(),
        origin = from, destination = to,
        live = FlightLiveData(FlightStatus.SCHEDULED, EventTimes(Instant.parse(dep)), EventTimes(Instant.parse(arr))), createdAt = Instant.EPOCH,
    )
    private val m = ap("MNL", "Manila", mnl); private val n = ap("NRT", "Tokyo", tyo)
    private val out = leg(m, n, "2026-12-10T03:30:00Z", "2026-12-10T07:40:00Z")
    private val back = leg(n, m, "2026-12-17T01:00:00Z", "2026-12-17T05:30:00Z")
    private val today = LocalDate.of(2026, 11, 29)

    @Test fun `suggests the uncovered nights between flights`() {
        val legs = listOf(out, back)
        val d = StaySuggestions.defaults(legs, TripSummaries.of(legs, { null }), emptyList(), today)
        assertThat(d).isEqualTo(StayDraftDefaults(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 17), StayPlace("Tokyo", tyo)))
    }

    @Test fun `once covered, suggests the night after the last stay`() {
        val legs = listOf(out, back)
        val s = Stay(id = 99, tripId = 1, name = "Gracery", checkIn = LocalDate.of(2026, 12, 10), checkOut = LocalDate.of(2026, 12, 17), timeZone = tyo, createdAt = Instant.EPOCH)
        val d = StaySuggestions.defaults(legs, TripSummaries.of(legs, { null }, stays = listOf(s)), listOf(s), today)
        assertThat(d.checkIn).isEqualTo(LocalDate.of(2026, 12, 17))
        assertThat(d.place).isEqualTo(StayPlace("Tokyo", tyo))
    }

    @Test fun `no flights, no stays falls back to today`() {
        val d = StaySuggestions.defaults(emptyList(), TripSummaries.of(emptyList(), { null }), emptyList(), today)
        assertThat(d).isEqualTo(StayDraftDefaults(today, today.plusDays(1), null))
        assertThat(StaySuggestions.places(listOf(out, back))).containsExactly(StayPlace("Manila", mnl), StayPlace("Tokyo", tyo)).inOrder()
    }
}
