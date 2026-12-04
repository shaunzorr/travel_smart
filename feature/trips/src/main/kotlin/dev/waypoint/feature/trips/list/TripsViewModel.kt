package dev.waypoint.feature.trips.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripOverview
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.feature.trips.components.FlightChoice
import dev.waypoint.feature.trips.components.FlightChoices
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TripsUiState(
    val loading: Boolean = true,
    val current: List<TripOverview> = emptyList(),
    val past: List<TripOverview> = emptyList(),
    val choices: List<FlightChoice> = emptyList(),
    val useMiles: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    /** A Claude key is saved, so importing from a confirmation works. */
    val canImport: Boolean = false,
)

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val trips: TripRepository,
    flights: FlightRepository,
    settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {
    val state: StateFlow<TripsUiState> = combine(trips.observeOverviews(), flights.observeFlights(), settings.settings) { overviews, all, s ->
        val (past, current) = overviews.partition { it.summary.phase == TripPhase.COMPLETED || it.summary.phase == TripPhase.EMPTY }
        val now = clock.now()
        TripsUiState(
            loading = false,
            current = current,
            past = past,
            choices = FlightChoices.build(all, overviews.associate { it.id to it.name }, now),
            useMiles = s.useMiles,
            today = LocalDate.now(),
            canImport = s.hasClaudeKey,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripsUiState())

    private val _created = Channel<Long>(Channel.BUFFERED)
    /** Emits the new trip's id so the screen can open it. */
    val created = _created.receiveAsFlow()

    fun create(name: String, flightIds: List<Long>) = viewModelScope.launch {
        if (name.isBlank() && flightIds.isEmpty()) return@launch
        _created.send(trips.create(name, flightIds))
    }
}
