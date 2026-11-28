package dev.waypoint.feature.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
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
            for (leg in pass.legs) {
                if (!flights.canLookUpLive(leg.date)) { missing += "${leg.flightDesignator} (older than 10 days — add from the logbook)"; continue }
                val found = (flights.search(leg.flightDesignator, leg.date) as? dev.waypoint.core.common.Outcome.Success)?.value
                    ?.firstOrNull { it.origin.code == leg.from && it.destination.code == leg.to }
                if (found == null) { missing += leg.flightDesignator; continue }
                val booking = dev.waypoint.core.model.Booking(
                    flightId = 0,
                    bookingReference = leg.bookingReference.ifBlank { null },
                    seat = leg.seat,
                    cabinClass = dev.waypoint.core.model.CabinClass.entries.firstOrNull { it.name == leg.cabin.name } ?: dev.waypoint.core.model.CabinClass.UNKNOWN,
                )
                added += flights.addFromCandidate(found, leg.date, booking)
            }
            if (added.size > 1) {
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
