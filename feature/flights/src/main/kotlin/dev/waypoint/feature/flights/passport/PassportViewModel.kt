package dev.waypoint.feature.flights.passport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.domain.passport.Passport
import dev.waypoint.core.domain.passport.PassportStamps
import dev.waypoint.core.domain.stats.DateRange
import dev.waypoint.core.model.Airport
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class PassportUiState(
    val loading: Boolean = true,
    val passport: Passport = Passport(emptyList()),
    /** Years that have at least one stamp, newest first, for the range chips. */
    val years: List<Int> = emptyList(),
    /** null = all time. */
    val year: Int? = null,
)

@HiltViewModel
class PassportViewModel @Inject constructor(
    flights: FlightRepository,
    private val reference: ReferenceRepository,
) : ViewModel() {
    private val airports = HashMap<String, Airport?>()
    private val year = MutableStateFlow<Int?>(null)

    val state: StateFlow<PassportUiState> = combine(flights.observeLogbook(), year) { list, y ->
        val all = list.map { it.flight }
        all.flatMap { listOf(it.origin.code, it.destination.code) }.toSet().forEach { c -> airports.getOrPut(c) { reference.airport(c) } }
        val lifetime = PassportStamps.build(all, airports::get)
        PassportUiState(
            loading = false,
            passport = if (y == null) lifetime else PassportStamps.build(all, airports::get, DateRange.year(y)),
            years = lifetime.stamps.map { it.date.year }.distinct().sortedDescending(),
            year = y,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PassportUiState())

    fun selectYear(y: Int?) { year.value = y }
}
