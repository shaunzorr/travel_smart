package dev.waypoint.core.data.importer

import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StoredFile
import dev.waypoint.core.model.TravelDocument
import java.time.Instant
import java.time.LocalDate

/** A flight read from a confirmation, checked against the airport database. */
data class DraftFlight(
    val ident: FlightIdent?,
    val date: LocalDate,
    val origin: AirportPoint,
    val destination: AirportPoint,
    val departure: Instant?,
    val arrival: Instant?,
    val booking: Booking?,
) {
    val label: String get() = ident?.display ?: "${origin.code}–${destination.code}"
}

/**
 * Everything found in a shared confirmation, ready to review. Stays, plans and the document
 * have no trip yet (tripId 0); [ImportRepository.apply] assigns it.
 */
data class ImportDraft(
    val tripName: String,
    val flights: List<DraftFlight> = emptyList(),
    val stays: List<Stay> = emptyList(),
    val plans: List<Plan> = emptyList(),
    /** Details for the document list (kind, title, reference); the shared [files] become its file. */
    val document: TravelDocument? = null,
    val files: List<StoredFile> = emptyList(),
    /** What Claude assumed or couldn't read. */
    val notes: String? = null,
    /** Items dropped because they didn't check out ("Flight ZZ1: unknown airport QQQ"). */
    val skipped: List<String> = emptyList(),
    /** An existing trip these dates fall in, offered as the default destination. */
    val suggestedTripId: Long? = null,
    val costUsd: Double = 0.0,
) {
    val isEmpty: Boolean get() = flights.isEmpty() && stays.isEmpty() && plans.isEmpty() && document == null
    val start: LocalDate? get() = listOfNotNull(flights.minOfOrNull { it.date }, stays.minOfOrNull { it.checkIn }, plans.minOfOrNull { it.startDate }).minOrNull()
    val end: LocalDate? get() = listOfNotNull(flights.maxOfOrNull { it.date }, stays.maxOfOrNull { it.checkOut }, plans.maxOfOrNull { it.lastDate }).maxOrNull()
}

/** Where reviewed items go. */
sealed interface ImportTarget {
    data class NewTrip(val name: String) : ImportTarget
    data class ExistingTrip(val id: Long) : ImportTarget
}

/** Which reviewed items to save (indices into the draft's lists). */
data class ImportSelection(
    val flights: Set<Int>,
    val stays: Set<Int>,
    val plans: Set<Int>,
    val keepDocument: Boolean,
    val target: ImportTarget,
)

data class ImportOutcome(val tripId: Long, val added: Int, val merged: Int, val problems: List<String>)
