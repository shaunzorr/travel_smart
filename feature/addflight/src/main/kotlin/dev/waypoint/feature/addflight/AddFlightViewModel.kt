package dev.waypoint.feature.addflight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.ZoneMath
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ManualFlightInput
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.FlightCandidate
import dev.waypoint.core.ui.BookingDraft
import dev.waypoint.core.ui.userMessage
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AddStep { SEARCH, RESULTS, DETAILS, MANUAL }

data class ManualForm(
    val flightNumber: String = "",
    val origin: Airport? = null,
    val destination: Airport? = null,
    val departureTime: LocalTime = LocalTime.of(9, 0),
    val arrivalTime: LocalTime = LocalTime.of(12, 0),
    val arrivalDayOffset: Int = 0,
)

data class AddFlightUiState(
    val step: AddStep = AddStep.SEARCH,
    val flightNumber: String = "",
    val date: LocalDate = LocalDate.now().plusDays(1),
    val searching: Boolean = false,
    val error: String? = null,
    val offerManual: Boolean = false,
    val needsApiKey: Boolean = false,
    val candidates: List<FlightCandidate> = emptyList(),
    val selected: FlightCandidate? = null,
    val booking: BookingDraft = BookingDraft(),
    val manual: ManualForm = ManualForm(),
    val airportResults: List<Airport> = emptyList(),
    val saving: Boolean = false,
    val use24Hour: Boolean = false,
    val savedFlightId: Long? = null,
)

@HiltViewModel
class AddFlightViewModel @Inject constructor(
    private val flights: FlightRepository,
    private val reference: ReferenceRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AddFlightUiState())
    val state: StateFlow<AddFlightUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.update { it.copy(use24Hour = settings.current().use24HourClock) } }
    }

    fun onFlightNumber(v: String) = _state.update { it.copy(flightNumber = v.uppercase().take(8), error = null) }
    fun onDate(d: LocalDate) = _state.update { it.copy(date = d, error = null) }

    fun search() {
        val s = _state.value
        if (FlightIdentParser.parse(s.flightNumber) == null) {
            _state.update { it.copy(error = "Enter a flight number like QF71 or PR218") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(searching = true, error = null, offerManual = false, needsApiKey = false) }
            when (val r = flights.search(s.flightNumber, s.date)) {
                is Outcome.Success -> when {
                    r.value.isEmpty() -> _state.update {
                        it.copy(searching = false, error = "No ${s.flightNumber} found departing that day.", offerManual = true)
                    }
                    r.value.size == 1 -> select(r.value.single(), _state.value.copy(searching = false, candidates = r.value))
                    else -> _state.update { it.copy(searching = false, candidates = r.value, step = AddStep.RESULTS) }
                }
                is Outcome.Failure -> _state.update {
                    it.copy(
                        searching = false,
                        error = r.error.userMessage(),
                        offerManual = r.error != AppError.Offline,
                        needsApiKey = r.error == AppError.NoApiKey || r.error is AppError.Unauthorized,
                    )
                }
            }
        }
    }

    fun select(candidate: FlightCandidate) = select(candidate, _state.value)

    private fun select(candidate: FlightCandidate, base: AddFlightUiState) {
        _state.value = base.copy(selected = candidate, step = AddStep.DETAILS)
    }

    fun onBooking(d: BookingDraft) = _state.update { it.copy(booking = d) }

    fun startManual() = _state.update {
        it.copy(step = AddStep.MANUAL, error = null, manual = it.manual.copy(flightNumber = it.manual.flightNumber.ifEmpty { it.flightNumber }))
    }

    fun onManual(f: ManualForm) = _state.update { it.copy(manual = f, error = null) }

    fun searchAirports(q: String) {
        viewModelScope.launch { _state.update { it.copy(airportResults = reference.searchAirports(q)) } }
    }

    fun back(): Boolean {
        val s = _state.value
        val prev = when (s.step) {
            AddStep.SEARCH -> return false
            AddStep.RESULTS, AddStep.MANUAL -> AddStep.SEARCH
            AddStep.DETAILS -> if (s.candidates.size > 1) AddStep.RESULTS else AddStep.SEARCH
        }
        _state.update { it.copy(step = prev, error = null) }
        return true
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val id = when (s.step) {
                AddStep.DETAILS -> {
                    val c = s.selected ?: return@launch
                    flights.addFromCandidate(c, s.date, s.booking.toBooking(0))
                }
                AddStep.MANUAL -> saveManual(s) ?: run {
                    _state.update { it.copy(saving = false) }
                    return@launch
                }
                else -> return@launch
            }
            _state.update { it.copy(saving = false, savedFlightId = id) }
        }
    }

    private suspend fun saveManual(s: AddFlightUiState): Long? {
        val m = s.manual
        val ident = FlightIdentParser.parse(m.flightNumber)
        val origin = m.origin
        val dest = m.destination
        if (ident == null || origin == null || dest == null) {
            _state.update { it.copy(error = "Flight number, origin and destination are required") }
            return null
        }
        val dep = ZoneMath.localToInstant(s.date, m.departureTime, origin.timeZone)
        val arr = ZoneMath.localToInstant(s.date.plusDays(m.arrivalDayOffset.toLong()), m.arrivalTime, dest.timeZone)
        if (!arr.isAfter(dep)) {
            _state.update { it.copy(error = "Arrival must be after departure (check the +1 day toggle)") }
            return null
        }
        return flights.addManual(ManualFlightInput(ident, s.date, origin.toPoint(), dest.toPoint(), dep, arr), s.booking.toBooking(0))
    }
}
