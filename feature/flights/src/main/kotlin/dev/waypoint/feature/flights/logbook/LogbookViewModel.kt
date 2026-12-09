package dev.waypoint.feature.flights.logbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.domain.stats.StatsCalculator
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.FlightWithBooking
import java.time.Duration
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** One History line, with everything it shows worked out once (not per recomposition). */
data class LogEntry(
    val item: FlightWithBooking,
    val airline: String?,
    val distanceKm: Double?,
    /** Airborne time when known, else gate-to-gate or scheduled (see StatsCalculator). */
    val duration: Duration?,
    /** Minutes late at the gate, from actual vs scheduled arrival; null when either is unknown. */
    val arrivalDelayMin: Long?,
)

data class LogYear(val year: Int, val entries: List<LogEntry>) {
    val distanceKm: Double get() = entries.sumOf { it.distanceKm ?: 0.0 }
}

data class LogbookUiState(
    val loading: Boolean = true,
    val years: List<LogYear> = emptyList(),
    val use24Hour: Boolean = false,
    val homeZone: ZoneId? = null,
    val useMiles: Boolean = false,
)

@HiltViewModel
class LogbookViewModel @Inject constructor(
    flights: FlightRepository,
    settings: SettingsRepository,
    private val reference: ReferenceRepository,
) : ViewModel() {
    private val airports = HashMap<String, Airport?>()

    val state: StateFlow<LogbookUiState> = combine(flights.observeLogbook(), settings.settings, settings.profile) { list, s, p ->
        val entries = list.map { entry(it) }
        LogbookUiState(
            loading = false,
            years = entries.groupBy { it.item.flight.localDepartureDate.year }.toSortedMap(compareByDescending { it }).map { (y, e) -> LogYear(y, e) },
            use24Hour = s.use24HourClock,
            homeZone = p.homeTimeZone,
            useMiles = s.useMiles,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogbookUiState())

    private suspend fun airport(code: String): Airport? = airports.getOrPut(code) { reference.airport(code) }

    private suspend fun entry(item: FlightWithBooking): LogEntry {
        val f = item.flight
        listOf(f.origin.code, f.destination.code).forEach { airport(it) }
        val lookup: (String) -> Airport? = { airports[it] }
        val arr = f.live.arrival
        val delay = if (arr.actual != null && arr.scheduled != null) Duration.between(arr.scheduled, arr.actual).toMinutes() else null
        // Operating carrier when known: that's who you actually flew with.
        val ident = f.operatingIdent?.let(FlightIdentParser::parse) ?: f.ident
        return LogEntry(
            item = item,
            airline = reference.airlineName(ident?.airlineIata ?: ident?.airlineIcao),
            distanceKm = StatsCalculator.distanceKm(f, lookup),
            duration = StatsCalculator.durationOf(f, lookup).first,
            arrivalDelayMin = delay,
        )
    }
}
