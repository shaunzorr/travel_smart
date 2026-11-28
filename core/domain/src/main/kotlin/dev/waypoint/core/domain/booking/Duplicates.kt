package dev.waypoint.core.domain.booking

import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.model.SeatTypeSource
import java.time.LocalDate

/** Is this the same flight the user already has? Used to stop duplicates from scans and lookups. */
object FlightMatch {
    /**
     * Same origin-local departure date and the same designator — compared IATA/ICAO-agnostic and
     * against the operating flight and codeshares (a pass may print "QF4218" for PR218).
     * Airports, when known on both sides, must agree too.
     */
    fun matches(f: Flight, designator: String, date: LocalDate, origin: String? = null, destination: String? = null): Boolean {
        if (f.localDepartureDate != date) return false
        if (origin != null && !sameAirport(f.origin.iata, f.origin.icao, origin)) return false
        if (destination != null && !sameAirport(f.destination.iata, f.destination.icao, destination)) return false
        val wanted = FlightIdentParser.parse(designator) ?: return false
        val candidates = listOfNotNull(f.ident) +
            listOfNotNull(f.operatingIdent).mapNotNull(FlightIdentParser::parse) +
            f.codeshares.mapNotNull(FlightIdentParser::parse)
        return candidates.any { sameIdent(it, wanted) }
    }

    fun sameIdent(a: FlightIdent, b: FlightIdent): Boolean {
        if (a.number.trimStart('0') != b.number.trimStart('0')) return false
        return (a.airlineIata != null && a.airlineIata == b.airlineIata) || (a.airlineIcao != null && a.airlineIcao == b.airlineIcao)
    }

    private fun sameAirport(iata: String?, icao: String?, code: String) =
        code.equals(iata, ignoreCase = true) || code.equals(icao, ignoreCase = true)
}

/** Result of filling blanks on an existing booking. */
data class BookingFill(val booking: Booking, val filled: List<String>) {
    val changed: Boolean get() = filled.isNotEmpty()
}

object BookingMerge {
    /**
     * Fills only what's missing on [existing] from [incoming]. Nothing the user entered is ever
     * overwritten. A seat the user typed stays even if the pass says otherwise.
     */
    fun fillBlanks(existing: Booking?, incoming: Booking): BookingFill {
        val base = existing ?: Booking(flightId = incoming.flightId)
        val filled = mutableListOf<String>()
        var b = base
        if (b.bookingReference.isNullOrBlank() && !incoming.bookingReference.isNullOrBlank()) {
            b = b.copy(bookingReference = incoming.bookingReference); filled += "booking ref ${incoming.bookingReference}"
        }
        if (b.seat.isNullOrBlank() && !incoming.seat.isNullOrBlank()) {
            // New seat: let the repository re-infer window/aisle unless the user set the type.
            b = b.copy(seat = incoming.seat, seatType = if (b.seatTypeSource == SeatTypeSource.USER) b.seatType else SeatType.UNKNOWN)
            filled += "seat ${incoming.seat}"
        }
        if (b.cabinClass == CabinClass.UNKNOWN && incoming.cabinClass != CabinClass.UNKNOWN) {
            b = b.copy(cabinClass = incoming.cabinClass); filled += "cabin"
        }
        if (b.checkInOpensAt == null && incoming.checkInOpensAt != null) {
            b = b.copy(checkInOpensAt = incoming.checkInOpensAt)
        }
        if (b.notes.isNullOrBlank() && !incoming.notes.isNullOrBlank()) {
            b = b.copy(notes = incoming.notes); filled += "notes"
        }
        return BookingFill(b, filled)
    }
}
