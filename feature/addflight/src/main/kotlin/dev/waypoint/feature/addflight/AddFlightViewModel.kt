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
import androidx.navigation.toRoute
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
    /** Past flights only: times are optional (stats estimate duration from distance). */
    val timesKnown: Boolean = true,
    val aircraftType: String = "",
    val registration: String = "",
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
    /** Set when the save matched a flight already in the app (blanks filled instead). */
    val savedNotice: String? = null,
    /** Past date and outside the cheap lookup window → history lookup must be confirmed. */
    val historyLookupCostUsd: Double = 0.0,
    val confirmHistoryLookup: Boolean = false,
    /** Shown after "Save & add another". */
    val lastSavedLabel: String? = null,
) {
    val isPast: Boolean get() = date.isBefore(LocalDate.now())
}

@HiltViewModel
class AddFlightViewModel @Inject constructor(
    savedState: androidx.lifecycle.SavedStateHandle,
    private val flights: FlightRepository,
    private val reference: ReferenceRepository,
    private val settings: SettingsRepository,
    private val trips: dev.waypoint.core.data.repository.TripRepository,
) : ViewModel() {

    private val prefill = savedState.toRoute<AddFlightDestination>()

    private val _state = MutableStateFlow(
        AddFlightUiState(
            flightNumber = prefill.flightNumber.orEmpty(),
            date = prefill.date?.let(LocalDate::parse)
                ?: if (prefill.past) LocalDate.now().minusDays(1) else LocalDate.now().plusDays(1),
            booking = BookingDraft(
                reference = prefill.bookingReference.orEmpty(),
                seat = prefill.seat.orEmpty(),
                cabin = prefill.cabin?.let { c -> dev.waypoint.core.model.CabinClass.entries.firstOrNull { it.name == c } }
                    ?: dev.waypoint.core.model.CabinClass.UNKNOWN,
            ),
        ),
    )
    val state: StateFlow<AddFlightUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.update { it.copy(use24Hour = settings.current().use24HourClock) } }
        // Scanned pass: the user already said which flight; look it up straight away.
        if (prefill.flightNumber != null && prefill.date != null) search()
    }

    fun onFlightNumber(v: String) = _state.update { it.copy(flightNumber = v.uppercase().take(8), error = null) }
    fun onDate(d: LocalDate) = _state.update { it.copy(date = d, error = null) }

    /** True when a past date is too old for the normal lookup and needs the paid history one. */
    fun needsHistoryLookup(): Boolean = _state.value.isPast && !flights.canLookUpLive(_state.value.date)

    fun search() {
        val s = _state.value
        if (FlightIdentParser.parse(s.flightNumber) == null) {
            _state.update { it.copy(error = "Enter a flight number like QF71 or PR218") }
            return
        }
        if (needsHistoryLookup() && !s.confirmHistoryLookup) {
            _state.update { it.copy(confirmHistoryLookup = true, historyLookupCostUsd = flights.historyLookupCostUsd) }
            return
        }
        runSearch(history = needsHistoryLookup())
    }

    fun dismissHistoryLookup() = _state.update { it.copy(confirmHistoryLookup = false) }

    fun confirmHistoryLookup() {
        _state.update { it.copy(confirmHistoryLookup = false) }
        runSearch(history = true)
    }

    private fun runSearch(history: Boolean) {
        val s = _state.value
        viewModelScope.launch {
            _state.update { it.copy(searching = true, error = null, offerManual = false, needsApiKey = false) }
            val result = if (history) flights.searchHistory(s.flightNumber, s.date) else flights.search(s.flightNumber, s.date)
            when (val r = result) {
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

    /** The search results as an ordered multi-stop chain (CEB→MNL→PER), or null. */
    fun legChain(): List<FlightCandidate>? =
        dev.waypoint.core.domain.trips.LegChains.chain(_state.value.candidates, { it.origin.code }, { it.destination.code })

    /** Adds every leg of a multi-stop flight and groups them into one trip. */
    fun addAllLegs() {
        val chain = legChain() ?: return
        val s = _state.value
        if (s.saving) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            // Booking ref applies to every leg; seat is leg-specific so it's left for per-leg editing.
            val shared = s.booking.copy(seat = "")
            val ids = chain.map { flights.addFromCandidate(it, s.date, shared.toBooking(0)).flightId }
            val name = dev.waypoint.core.domain.trips.LegChains.tripName(chain, chain.first().ident.display, { it.origin.code }, { it.destination.code })
            val tripId = trips.createAndAssign(name, ids.first())
            ids.drop(1).forEach { trips.assign(it, tripId) }
            _state.update { it.copy(saving = false, savedFlightId = ids.first()) }
        }
    }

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
            val result = when (s.step) {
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
            _state.update { it.copy(saving = false, savedFlightId = result.flightId, savedNotice = result.notice) }
        }
    }

    /** Logbook backfill: save, then start the next leg from where this one landed. */
    fun saveAndAddAnother() {
        val s = _state.value
        if (s.saving || !s.isPast) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            val result = savePast(s)
            _state.update {
                if (result == null) it.copy(saving = false)
                else it.copy(
                    saving = false,
                    lastSavedLabel = result.notice ?: ((s.manual.flightNumber.ifBlank { null } ?: "${s.manual.origin?.code}–${s.manual.destination?.code}") + " on " + s.date),
                    manual = ManualForm(origin = s.manual.destination, timesKnown = s.manual.timesKnown),
                    booking = BookingDraft(),
                    error = null,
                )
            }
        }
    }

    private suspend fun saveManual(s: AddFlightUiState): dev.waypoint.core.data.repository.AddResult? = if (s.isPast) savePast(s) else saveUpcoming(s)

    private suspend fun savePast(s: AddFlightUiState): dev.waypoint.core.data.repository.AddResult? {
        val m = s.manual
        val origin = m.origin
        val dest = m.destination
        if (origin == null || dest == null) {
            _state.update { it.copy(error = "Origin and destination are required") }
            return null
        }
        val ident = m.flightNumber.takeIf { it.isNotBlank() }?.let {
            FlightIdentParser.parse(it) ?: run {
                _state.update { st -> st.copy(error = "That flight number doesn't look right (or leave it empty)") }
                return null
            }
        }
        var dep: java.time.Instant? = null
        var arr: java.time.Instant? = null
        if (m.timesKnown) {
            dep = ZoneMath.localToInstant(s.date, m.departureTime, origin.timeZone)
            arr = ZoneMath.localToInstant(s.date.plusDays(m.arrivalDayOffset.toLong()), m.arrivalTime, dest.timeZone)
            if (!arr.isAfter(dep)) {
                _state.update { it.copy(error = "Arrival must be after departure (check the +1 day toggle)") }
                return null
            }
        }
        return flights.addPast(
            dev.waypoint.core.data.repository.PastFlightInput(
                ident = ident,
                localDate = s.date,
                origin = origin.toPoint(),
                destination = dest.toPoint(),
                actualDeparture = dep,
                actualArrival = arr,
                aircraftType = m.aircraftType,
                registration = m.registration,
            ),
            s.booking.toBooking(0),
        )
    }

    private suspend fun saveUpcoming(s: AddFlightUiState): dev.waypoint.core.data.repository.AddResult? {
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
