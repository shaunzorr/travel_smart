package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.booking.BookingMerge
import dev.waypoint.core.domain.booking.FlightMatch
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.model.SeatTypeSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class DuplicatesTest {
    private val date = LocalDate.of(2026, 11, 28)
    private val flight = Flight(
        id = 7,
        ident = FlightIdent("PR", "PAL", "224"),
        operatingIdent = null,
        codeshares = listOf("QF4224"),
        localDepartureDate = date,
        origin = AirportPoint("PER", "YPPH", null, "Perth", ZoneId.of("Australia/Perth")),
        destination = AirportPoint("MNL", "RPLL", null, "Manila", ZoneId.of("Asia/Manila")),
        live = FlightLiveData(FlightStatus.SCHEDULED, EventTimes(null), EventTimes(null)),
        createdAt = Instant.EPOCH,
    )

    @Test fun `matches same flight in IATA, ICAO, leading zeros and codeshare forms`() {
        assertThat(FlightMatch.matches(flight, "PR224", date)).isTrue()
        assertThat(FlightMatch.matches(flight, "PAL224", date)).isTrue()
        assertThat(FlightMatch.matches(flight, "PR0224", date)).isTrue()
        assertThat(FlightMatch.matches(flight, "QF4224", date)).isTrue()
        assertThat(FlightMatch.matches(flight, "PR224", date, "PER", "MNL")).isTrue()
        assertThat(FlightMatch.matches(flight, "PR224", date, "YPPH", null)).isTrue()
    }

    @Test fun `different date, number or airports is not a match`() {
        assertThat(FlightMatch.matches(flight, "PR224", date.plusDays(1))).isFalse()
        assertThat(FlightMatch.matches(flight, "PR223", date)).isFalse()
        assertThat(FlightMatch.matches(flight, "5J224", date)).isFalse()
        assertThat(FlightMatch.matches(flight, "PR224", date, "MNL", "PER")).isFalse()
        assertThat(FlightMatch.matches(flight.copy(ident = null), "PR224", date)).isFalse()
    }

    @Test fun `fills blanks only`() {
        val existing = Booking(7, bookingReference = null, seat = null, notes = "bags 23kg")
        val r = BookingMerge.fillBlanks(existing, Booking(7, bookingReference = "XYZ789", seat = "45J", cabinClass = CabinClass.ECONOMY, notes = "ignored"))
        assertThat(r.booking.bookingReference).isEqualTo("XYZ789")
        assertThat(r.booking.seat).isEqualTo("45J")
        assertThat(r.booking.cabinClass).isEqualTo(CabinClass.ECONOMY)
        assertThat(r.booking.notes).isEqualTo("bags 23kg")
        assertThat(r.filled).containsExactly("booking ref XYZ789", "seat 45J", "cabin").inOrder()
    }

    @Test fun `never overwrites what the user entered`() {
        val existing = Booking(7, bookingReference = "ABC123", seat = "12A", seatType = SeatType.AISLE, seatTypeSource = SeatTypeSource.USER, cabinClass = CabinClass.BUSINESS)
        val r = BookingMerge.fillBlanks(existing, Booking(7, bookingReference = "XYZ789", seat = "45J", cabinClass = CabinClass.ECONOMY))
        assertThat(r.booking).isEqualTo(existing)
        assertThat(r.changed).isFalse()
    }

    @Test fun `no existing booking takes the incoming one`() {
        val r = BookingMerge.fillBlanks(null, Booking(7, bookingReference = "XYZ789", seat = "45J"))
        assertThat(r.booking.seat).isEqualTo("45J")
        assertThat(r.changed).isTrue()
    }
}
