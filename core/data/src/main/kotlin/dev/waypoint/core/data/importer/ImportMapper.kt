package dev.waypoint.core.data.importer

import dev.waypoint.core.common.time.ZoneResolver
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.DocumentKind
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.PlanKind
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StayKind
import dev.waypoint.core.model.TravelDocument
import dev.waypoint.data.ai.ExtractedFlight
import dev.waypoint.data.ai.ExtractedItinerary
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Turns Claude's strings into checked app models. Pure: airports come in as a lookup. Nothing
 * Claude says is trusted blindly: airport codes must exist, dates must parse, and a bad field
 * drops that field (or that item, listed in [ImportDraft.skipped]), never the whole import.
 */
object ImportMapper {
    fun map(ex: ExtractedItinerary, airports: (String) -> Airport?, now: Instant, phoneZone: ZoneId): ImportDraft {
        val skipped = mutableListOf<String>()
        val flights = ex.flights.mapNotNull { f -> flight(f, airports, skipped) }
        // Zone for stays/plans with no usable zone: the city a flight lands in, else the last arrival, else the phone.
        val landings = flights.map { it.destination }
        fun zoneFor(declared: String?, city: String?): ZoneId =
            declared?.takeIf { it.isNotBlank() }?.let(ZoneResolver::resolve)
                ?: city?.let { c -> landings.firstOrNull { it.displayCity.equals(c.trim(), ignoreCase = true) }?.timeZone }
                ?: landings.lastOrNull()?.timeZone
                ?: phoneZone

        val stays = ex.stays.mapNotNull { s ->
            val checkIn = date(s.checkIn); val checkOut = date(s.checkOut)
            if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) { skipped += "Stay “${s.name}”: dates unreadable"; return@mapNotNull null }
            Stay(
                tripId = 0, kind = enumOr(s.kind, StayKind.OTHER), name = s.name.trim(), address = s.address?.trim()?.ifEmpty { null },
                checkIn = checkIn, checkOut = checkOut, checkInTime = time(s.checkInTime), checkOutTime = time(s.checkOutTime),
                timeZone = zoneFor(s.timeZone, s.city), confirmation = s.confirmation?.trim()?.ifEmpty { null }, phone = s.phone?.trim()?.ifEmpty { null },
                createdAt = now,
            )
        }
        val plans = ex.plans.mapNotNull { p ->
            val start = date(p.startDate) ?: run { skipped += "“${p.title}”: date unreadable"; return@mapNotNull null }
            val end = date(p.endDate)?.takeIf { !it.isBefore(start) }
            Plan(
                tripId = 0, kind = enumOr(p.kind, PlanKind.OTHER), title = p.title.trim(),
                startDate = start, startTime = time(p.startTime), endDate = end, endTime = time(p.endTime).takeIf { end != null },
                timeZone = zoneFor(p.timeZone, null), location = p.location?.trim()?.ifEmpty { null }, endLocation = p.endLocation?.trim()?.ifEmpty { null },
                confirmation = p.confirmation?.trim()?.ifEmpty { null }, phone = p.phone?.trim()?.ifEmpty { null }, createdAt = now,
            )
        }
        val document = ex.document?.let { d ->
            TravelDocument(
                kind = enumOr(d.kind, DocumentKind.BOOKING), title = d.title.trim(), reference = d.reference?.trim()?.ifEmpty { null },
                phone = d.phone?.trim()?.ifEmpty { null }, expiresOn = date(d.expiresOn), createdAt = now,
            )
        }
        val name = ex.tripName.text()
            ?: stays.firstOrNull()?.let { it.address?.substringAfterLast(',')?.trim() }
            ?: flights.firstOrNull()?.destination?.displayCity
            ?: plans.firstOrNull()?.title
            ?: document?.title
            ?: "Trip"
        return ImportDraft(name, flights, stays, plans, document, notes = ex.notes.text(), skipped = skipped)
    }

    private fun flight(f: ExtractedFlight, airports: (String) -> Airport?, skipped: MutableList<String>): DraftFlight? {
        val label = listOfNotNull(f.airline, f.flightNumber).joinToString("").ifEmpty { "${f.from}–${f.to}" }
        val origin = airports(f.from.trim().uppercase()) ?: run { skipped += "Flight $label: unknown airport ${f.from}"; return null }
        val dest = airports(f.to.trim().uppercase()) ?: run { skipped += "Flight $label: unknown airport ${f.to}"; return null }
        val date = date(f.date) ?: run { skipped += "Flight $label: date unreadable"; return null }
        val ident = f.flightNumber?.filter(Char::isDigit)?.trimStart('0')?.ifEmpty { null }?.let { n ->
            f.airline?.trim()?.uppercase()?.takeIf { it.length == 2 }?.let { FlightIdent(it, null, n) }
        }
        val dep = time(f.departureTime)?.let { date.atTime(it).atZone(origin.timeZone).toInstant() }
        val arrDate = date(f.arrivalDate) ?: date
        val arr = time(f.arrivalTime)?.let { t ->
            var a = arrDate.atTime(t).atZone(dest.timeZone).toInstant()
            // "Arrives 06:10" with no date after a late departure means the next day.
            if (f.arrivalDate.isNullOrBlank() && dep != null && !a.isAfter(dep)) a = arrDate.plusDays(1).atTime(t).atZone(dest.timeZone).toInstant()
            a
        }
        val ref = f.bookingReference.text()?.uppercase()
        val seat = f.seat.text()?.uppercase()
        val cabin = enumOr(f.cabin, CabinClass.UNKNOWN)
        val booking = if (ref != null || seat != null || cabin != CabinClass.UNKNOWN) Booking(flightId = 0, bookingReference = ref, seat = seat, cabinClass = cabin) else null
        return DraftFlight(ident, date, origin.toPoint(), dest.toPoint(), dep, arr, booking)
    }

    /** Claude leaves unknown text fields empty (see ItinerarySchema): blank means absent. */
    private fun String?.text(): String? = this?.trim()?.ifEmpty { null }

    internal fun date(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
    internal fun time(s: String?): LocalTime? = s?.let { runCatching { LocalTime.parse(it.trim()) }.getOrNull() }
    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n.trim().uppercase() } } ?: default
}
