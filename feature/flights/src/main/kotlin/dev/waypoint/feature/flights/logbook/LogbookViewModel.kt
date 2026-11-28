package dev.waypoint.feature.flights.logbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.model.FlightWithBooking
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LogbookUiState(
    val loading: Boolean = true,
    val byYear: List<Pair<Int, List<FlightWithBooking>>> = emptyList(),
    val use24Hour: Boolean = false,
    val homeZone: ZoneId? = null,
)

@HiltViewModel
class LogbookViewModel @Inject constructor(flights: FlightRepository, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<LogbookUiState> = combine(flights.observeLogbook(), settings.settings, settings.profile) { list, s, p ->
        LogbookUiState(
            loading = false,
            byYear = list.groupBy { it.flight.localDepartureDate.year }.toSortedMap(compareByDescending { it }).toList(),
            use24Hour = s.use24HourClock,
            homeZone = p.homeTimeZone,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogbookUiState())
}
