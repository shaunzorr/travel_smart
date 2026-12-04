package dev.waypoint.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.UsageRepository
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.domain.budget.BudgetStatus
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.AppSettings
import dev.waypoint.core.model.Profile
import dev.waypoint.core.model.QuietHours
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val profile: Profile = Profile(),
    val budget: BudgetStatus = BudgetStatus(0.0, AppSettings.DEFAULT_BUDGET_USD),
    val callsThisMonth: Int = 0,
    val airportResults: List<Airport> = emptyList(),
    val homeAirport: Airport? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val reference: ReferenceRepository,
    usage: UsageRepository,
    private val tracking: TrackingController,
) : ViewModel() {

    private val airportResults = MutableStateFlow<List<Airport>>(emptyList())
    private val homeAirport = MutableStateFlow<Airport?>(null)

    val state: StateFlow<SettingsUiState> = combine(
        repo.settings,
        repo.profile,
        usage.observeBudget(),
        usage.observeCallsThisMonth(),
        combine(airportResults, homeAirport) { r, h -> r to h },
    ) { s, p, b, calls, (results, home) ->
        SettingsUiState(s, p, b, calls, results, home)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        viewModelScope.launch {
            repo.currentProfile().homeAirportCode?.let { homeAirport.value = reference.airport(it) }
        }
    }

    fun saveClaudeKey(key: String) = viewModelScope.launch { if (key.isNotBlank()) repo.setClaudeKey(key) }
    fun clearClaudeKey() = viewModelScope.launch { repo.clearClaudeKey() }

    fun saveApiKey(key: String) = viewModelScope.launch {
        if (key.isBlank()) return@launch
        repo.setApiKey(key)
        tracking.reschedule()
    }

    fun clearApiKey() = viewModelScope.launch { repo.clearApiKey(); tracking.reschedule() }

    fun setBudget(usd: Double) = viewModelScope.launch { repo.setBudget(usd); tracking.reschedule() }
    fun setDelayThreshold(min: Int) = viewModelScope.launch { repo.setDelayThreshold(min) }
    fun setTurnaround(min: Int) = viewModelScope.launch { repo.setTurnaround(min) }
    fun setQuietHours(q: QuietHours) = viewModelScope.launch { repo.setQuietHours(q) }
    fun setUse24Hour(b: Boolean) = viewModelScope.launch { repo.setUse24Hour(b) }
    fun setShowWeather(b: Boolean) = viewModelScope.launch { repo.setShowWeather(b) }
    fun setShowLogos(b: Boolean) = viewModelScope.launch { repo.setShowLogos(b) }
    fun setReminders(r: dev.waypoint.core.model.ReminderSettings) = viewModelScope.launch { repo.setReminders(r); tracking.reschedule() }

    fun searchAirports(q: String) = viewModelScope.launch { airportResults.value = reference.searchAirports(q) }

    fun setHomeAirport(a: Airport) = viewModelScope.launch {
        homeAirport.value = a
        airportResults.value = emptyList()
        val p = repo.currentProfile()
        repo.saveProfile(p.copy(homeAirportCode = a.code, homeTimeZone = a.timeZone))
    }

    fun setPassportExpiry(date: LocalDate?) = viewModelScope.launch {
        repo.saveProfile(repo.currentProfile().copy(passportExpiry = date))
    }
}
