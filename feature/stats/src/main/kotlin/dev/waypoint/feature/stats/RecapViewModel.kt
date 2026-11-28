package dev.waypoint.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.StatsRepository
import dev.waypoint.core.domain.stats.DateRange
import dev.waypoint.core.domain.stats.FlightStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class RecapUiState(val stats: FlightStats? = null, val useMiles: Boolean = false)

@HiltViewModel(assistedFactory = RecapViewModel.Factory::class)
class RecapViewModel @AssistedInject constructor(
    @Assisted year: Int,
    repo: StatsRepository,
    settings: SettingsRepository,
) : ViewModel() {
    @AssistedFactory interface Factory { fun create(year: Int): RecapViewModel }

    val state: StateFlow<RecapUiState> = combine(repo.observe(flowOf(DateRange.year(year))), settings.settings) { s, st -> RecapUiState(s, st.useMiles) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecapUiState())
}
