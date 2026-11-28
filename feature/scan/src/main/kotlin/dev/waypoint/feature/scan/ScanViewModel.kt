package dev.waypoint.feature.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import dev.waypoint.core.bcbp.BoardingPassLeg
import dev.waypoint.core.bcbp.BcbpParser
import dev.waypoint.core.bcbp.BcbpResult
import dev.waypoint.core.bcbp.BoardingPass
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ScanUiState(
    val pass: BoardingPass? = null,
    val message: String? = null,
    val addingAll: Boolean = false,
    /** First added flight id, once "add all" completes. */
    val addedFlightId: Long? = null,
    /** A scanned leg matched a flight already in the app: open it with this note. */
    val openExisting: Pair<Long, String>? = null,
    /** A scanned leg is new: hand it to the add-flight flow (one lookup). */
    val proceedWith: dev.waypoint.core.bcbp.BoardingPassLeg? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val flights: dev.waypoint.core.data.repository.FlightRepository,
    private val trips: dev.waypoint.core.data.repository.TripRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    /** Camera frames call this many times a second; the first good pass wins. */
    fun onRawValues(values: List<String>) {
        if (_state.value.pass != null) return
        val pass = values.firstNotNullOfOrNull { (BcbpParser.parse(it) as? BcbpResult.Success)?.pass }
        if (pass != null) {
            _state.update { it.copy(pass = pass, message = null) }
        } else if (values.isNotEmpty()) {
            val reason = values.firstNotNullOfOrNull { (BcbpParser.parse(it) as? BcbpResult.Failure)?.reason }
            _state.update { it.copy(message = "Found a barcode, but it isn't a boarding pass" + (reason?.let { r -> " ($r)" } ?: "")) }
        }
    }

    fun onImageResult(values: List<String>?) {
        when {
            values == null -> _state.update { it.copy(message = "Couldn't read that image") }
            values.isEmpty() -> _state.update { it.copy(message = "No barcode found in that image. Crop closer to the barcode and try again.") }
            else -> onRawValues(values)
        }
    }

    fun reset() = _state.update { ScanUiState() }

    private fun BoardingPassLeg.toBooking() = dev.waypoint.core.model.Booking(
        flightId = 0,
        bookingReference = bookingReference.ifBlank { null },
        seat = seat,
        cabinClass = dev.waypoint.core.model.CabinClass.entries.firstOrNull { it.name == cabin.name } ?: dev.waypoint.core.model.CabinClass.UNKNOWN,
    )

    /** One leg: if the flight is already in the app, fill its blanks (free); otherwise go add it. */
    fun chooseLeg(leg: BoardingPassLeg) {
        viewModelScope.launch {
            val existing = flights.findExisting(leg.flightDesignator, leg.date, leg.from, leg.to)
            if (existing == null) {
                _state.update { it.copy(proceedWith = leg) }
                return@launch
            }
            val fill = flights.fillBlanks(existing.id, leg.toBooking())
            val note = "Already had ${existing.label}" + if (fill.changed) " — added ${fill.filled.joinToString(", ")}" else " — nothing new on this pass"
            _state.update { it.copy(openExisting = existing.id to note) }
        }
    }

    fun navigated() = _state.update { it.copy(openExisting = null, proceedWith = null) }

    /**
     * Multi-leg pass: look up and add every leg, each with its own seat/PNR/cabin, as one trip.
     * Legs the provider can't find are reported, never guessed.
     */
    fun addAllLegs() {
        val pass = _state.value.pass ?: return
        if (_state.value.addingAll) return
        viewModelScope.launch {
            _state.update { it.copy(addingAll = true, message = null) }
            val added = mutableListOf<Long>()
            val missing = mutableListOf<String>()
            var merged = 0
            for (leg in pass.legs) {
                // Already in the app: fill blanks, no lookup, no duplicate.
                flights.findExisting(leg.flightDesignator, leg.date, leg.from, leg.to)?.let { existing ->
                    flights.fillBlanks(existing.id, leg.toBooking())
                    added += existing.id
                    merged++
                    continue
                }
                if (!flights.canLookUpLive(leg.date)) { missing += "${leg.flightDesignator} (older than 10 days — add from the logbook)"; continue }
                val found = (flights.search(leg.flightDesignator, leg.date) as? dev.waypoint.core.common.Outcome.Success)?.value
                    ?.firstOrNull { it.origin.code == leg.from && it.destination.code == leg.to }
                if (found == null) { missing += leg.flightDesignator; continue }
                added += flights.addFromCandidate(found, leg.date, leg.toBooking()).flightId
            }
            if (added.size > 1 && merged < added.size) {
                val name = "${pass.legs.first().from} → ${pass.legs.last().to}"
                val tripId = trips.createAndAssign(name, added.first())
                added.drop(1).forEach { trips.assign(it, tripId) }
            }
            _state.update {
                it.copy(
                    addingAll = false,
                    addedFlightId = added.firstOrNull(),
                    message = if (missing.isEmpty()) null else "Couldn't add: ${missing.joinToString()}",
                )
            }
        }
    }
}
