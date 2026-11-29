package dev.waypoint.feature.trips.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripOverview
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.ui.map.MapLabel
import dev.waypoint.core.ui.map.MapLabels
import dev.waypoint.core.ui.map.MapRoute
import dev.waypoint.feature.trips.TripDetailDestination
import dev.waypoint.feature.trips.components.FlightChoice
import dev.waypoint.feature.trips.components.FlightChoices
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TripMapData(val points: List<LatLon>, val routes: List<MapRoute>, val labels: List<MapLabel>)

data class TripDetailUiState(
    val loading: Boolean = true,
    /** Null once loaded means the trip no longer exists (deleted, or its last flight removed). */
    val overview: TripOverview? = null,
    val map: TripMapData? = null,
    val choices: List<FlightChoice> = emptyList(),
    val useMiles: Boolean = false,
    val use24Hour: Boolean = false,
    val homeZone: ZoneId? = null,
    val today: LocalDate = LocalDate.now(),
) {
    val gone: Boolean get() = !loading && overview == null
}

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val trips: TripRepository,
    flights: FlightRepository,
    settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val tripId = savedState.toRoute<TripDetailDestination>().tripId

    val state: StateFlow<TripDetailUiState> = combine(
        trips.observeOverview(tripId),
        trips.observeTrips(),
        flights.observeFlights(),
        settings.settings,
        settings.profile,
    ) { o, allTrips, all, s, p ->
        TripDetailUiState(
            loading = false,
            overview = o,
            map = o?.let(::mapData),
            choices = FlightChoices.build(all, allTrips.associate { it.trip.id to it.trip.name }, clock.now(), excludeTrip = tripId),
            useMiles = s.useMiles,
            use24Hour = s.use24HourClock,
            homeZone = p.homeTimeZone,
            today = LocalDate.now(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripDetailUiState())

    private fun mapData(o: TripOverview): TripMapData? {
        val legs = o.trip.legs.map { it.flight }.filter { !it.live.isCancelled }
        val routes = legs.mapNotNull { f ->
            val a = o.airports[f.origin.code] ?: return@mapNotNull null
            val b = o.airports[f.destination.code] ?: return@mapNotNull null
            MapRoute(LatLon(a.latitude, a.longitude), LatLon(b.latitude, b.longitude), highlighted = f.id == o.summary.nextLegId || o.summary.nextLegId == null)
        }
        if (routes.isEmpty()) return null
        val visited = o.summary.airportCodes.distinct().mapNotNull { o.airports[it] }
        return TripMapData(
            points = visited.map { LatLon(it.latitude, it.longitude) },
            routes = routes,
            // One label per city: Narita and Haneda would both draw "Tokyo" on top of each other.
            labels = visited.distinctBy { MapLabels.cityName(it) }.map { MapLabels.endpoint(it).copy(text = MapLabels.cityName(it)) },
        )
    }

    fun rename(name: String) = viewModelScope.launch { trips.rename(tripId, name) }
    fun delete() = viewModelScope.launch { trips.delete(tripId) }
    fun addFlights(ids: List<Long>) = viewModelScope.launch { trips.addFlights(tripId, ids) }
    fun removeFlight(flightId: Long) = viewModelScope.launch { trips.assign(flightId, null) }
}
