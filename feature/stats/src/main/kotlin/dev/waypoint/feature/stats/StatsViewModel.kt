package dev.waypoint.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.StatsRepository
import dev.waypoint.core.domain.stats.DateRange
import dev.waypoint.core.domain.stats.FlightStats
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RangePreset(val label: String) { THIS_YEAR("This year"), LAST_YEAR("Last year"), ALL("All time"), CUSTOM("Custom") }

data class StatsUiState(
    val loading: Boolean = true,
    val stats: FlightStats? = null,
    val preset: RangePreset = RangePreset.ALL,
    val custom: DateRange = DateRange.ALL,
    val useMiles: Boolean = false,
)

@HiltViewModel
class StatsViewModel @Inject constructor(repo: StatsRepository, private val settings: SettingsRepository) : ViewModel() {
    private val preset = MutableStateFlow(RangePreset.ALL)
    private val custom = MutableStateFlow(DateRange.ALL)

    private val range = combine(preset, custom) { p, c -> rangeFor(p, c) }

    val state: StateFlow<StatsUiState> = combine(repo.observe(range), preset, custom, settings.settings.map { it.useMiles }) { s, p, c, miles ->
        StatsUiState(false, s, p, c, miles)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun select(p: RangePreset) { preset.value = p }
    fun setCustom(start: LocalDate?, end: LocalDate?) { custom.value = DateRange(start, end); preset.value = RangePreset.CUSTOM }
    fun toggleUnits() = viewModelScope.launch { settings.setUseMiles(!state.value.useMiles) }

    private fun rangeFor(p: RangePreset, c: DateRange): DateRange {
        val year = LocalDate.now().year
        return when (p) {
            RangePreset.THIS_YEAR -> DateRange.year(year)
            RangePreset.LAST_YEAR -> DateRange.year(year - 1)
            RangePreset.ALL -> DateRange.ALL
            RangePreset.CUSTOM -> c
        }
    }
}
