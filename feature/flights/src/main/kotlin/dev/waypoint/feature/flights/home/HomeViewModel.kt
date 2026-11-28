package dev.waypoint.feature.flights.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.UsageRepository
import dev.waypoint.core.data.tracking.RefreshOutcome
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.model.FlightWithBooking
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val upcoming: List<FlightWithBooking> = emptyList(),
    val recent: List<FlightWithBooking> = emptyList(),
    val hasApiKey: Boolean = true,
    val budgetLevel: BudgetLevel = BudgetLevel.NORMAL,
    val use24Hour: Boolean = false,
    val homeZone: ZoneId? = null,
    val refreshing: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val flights: FlightRepository,
    settings: SettingsRepository,
    usage: UsageRepository,
    private val tracking: TrackingController,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<HomeUiState> = combine(
        flights.observeFlights(),
        settings.settings,
        settings.profile,
        usage.observeBudget(),
        refreshing,
    ) { all, s, profile, budget, isRefreshing ->
        val now = Instant.now()
        val tracked = all.filterNot { it.flight.isHistorical } // logged history lives in the logbook
        val (done, active) = tracked.partition { isFinished(it, now) }
        HomeUiState(
            loading = false,
            upcoming = active.sortedBy { it.flight.live.departure.best },
            recent = done.sortedByDescending { it.flight.live.departure.best }.take(RECENT_LIMIT),
            hasApiKey = s.hasApiKey,
            budgetLevel = budget.level,
            use24Hour = s.use24HourClock,
            homeZone = profile.homeTimeZone,
            refreshing = isRefreshing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                for (item in state.value.upcoming) {
                    val r = tracking.refresh(item.flight.id)
                    if (r is RefreshOutcome.Failed) break // same error would repeat for every flight
                }
            } finally {
                refreshing.value = false
            }
        }
    }

    private fun isFinished(item: FlightWithBooking, now: Instant): Boolean {
        val live = item.flight.live
        if (live.isCancelled) return (live.departure.scheduled ?: now).isBefore(now)
        val arrival = live.arrival.best ?: return false
        return live.hasLanded && arrival.plus(KEEP_ON_HOME_AFTER_ARRIVAL).isBefore(now) ||
            arrival.plus(Duration.ofHours(12)).isBefore(now)
    }

    private companion object {
        val KEEP_ON_HOME_AFTER_ARRIVAL: Duration = Duration.ofHours(3)
        const val RECENT_LIMIT = 5
    }
}
