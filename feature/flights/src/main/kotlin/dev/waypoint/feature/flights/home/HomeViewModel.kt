package dev.waypoint.feature.flights.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.UsageRepository
import dev.waypoint.core.data.tracking.RefreshOutcome
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.data.repository.TripWithFlights
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.domain.trips.Connections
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
    /** Extra context line per flight id: trip leg / connection. */
    val context: Map<Long, ContextLine> = emptyMap(),
    val showLogos: Boolean = false,
    /** Airline display name per flight id (bundled OpenFlights data). */
    val airlineNames: Map<Long, String> = emptyMap(),
)

data class ContextLine(val text: String, val warning: Boolean)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val flights: FlightRepository,
    settings: SettingsRepository,
    usage: UsageRepository,
    private val tracking: TrackingController,
    private val tripRepo: TripRepository,
    private val reference: dev.waypoint.core.data.repository.ReferenceRepository,
) : ViewModel() {

    /** Operating carrier when known — that's who you actually fly with. */
    private suspend fun airlineName(f: dev.waypoint.core.model.Flight): String? {
        val op = f.operatingIdent?.let { dev.waypoint.core.domain.ident.FlightIdentParser.parse(it) }
        val id = op ?: f.ident ?: return null
        return reference.airlineName(id.airlineIata ?: id.airlineIcao)
    }

    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<HomeUiState> = combine(
        flights.observeFlights(),
        settings.settings,
        settings.profile,
        usage.observeBudget(),
        combine(refreshing, tripRepo.observeTrips()) { r, t -> r to t },
    ) { all, s, profile, budget, (isRefreshing, trips) ->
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
            context = contextLines(active, trips),
            showLogos = s.showAirlineLogos,
            airlineNames = (active + done).mapNotNull { item -> airlineName(item.flight)?.let { item.flight.id to it } }.toMap(),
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

    private fun contextLines(active: List<FlightWithBooking>, trips: List<TripWithFlights>): Map<Long, ContextLine> {
        val out = mutableMapOf<Long, ContextLine>()
        val connections = Connections.find(active.map { it.flight })
        for (c in connections) {
            val tight = c.isTight(Connections.DEFAULT_TIGHT)
            val text = when {
                c.isMissed -> "Connection to ${c.outbound.label} at ${c.airportCode} looks missed"
                else -> "Then ${c.outbound.label} · ${Countdown.formatDuration(c.time)} at ${c.airportCode}" + if (tight) " · tight" else ""
            }
            out[c.inbound.id] = ContextLine(text, tight || c.isMissed)
        }
        for (t in trips) {
            val legs = t.legs
            if (legs.size < 2) continue
            legs.forEachIndexed { i, l ->
                if (l.flight.id in out) return@forEachIndexed
                val last = legs.last().flight
                val ends = last.live.arrival.best?.let { " · arrive ${last.destination.code} in ${Countdown.format(Duration.between(Instant.now(), it))}" }.orEmpty()
                out[l.flight.id] = ContextLine("${t.trip.name} · leg ${i + 1} of ${legs.size}$ends", false)
            }
        }
        return out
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
