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
import dev.waypoint.core.data.repository.TripContentRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.domain.trips.PackingTemplate
import dev.waypoint.core.model.ChecklistItem
import dev.waypoint.core.model.TravelDocument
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

/** A document plus where it hangs in the trip ("Flight PR428", "Stay: Gracery"); null = whole trip. */
data class TripDocumentItem(val doc: TravelDocument, val attachedTo: String?)

data class TripDetailUiState(
    val loading: Boolean = true,
    val documents: List<TripDocumentItem> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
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
    private val content: TripContentRepository,
    flights: FlightRepository,
    settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val tripId = savedState.toRoute<TripDetailDestination>().tripId

    val state: StateFlow<TripDetailUiState> = combine(
        trips.observeOverview(tripId),
        trips.observeTrips(),
        flights.observeFlights(),
        combine(settings.settings, settings.profile) { s, p -> s to p },
        combine(content.observeDocuments(), content.observeChecklist()) { d, c -> d to c },
    ) { o, allTrips, all, (s, p), (docs, list) ->
        TripDetailUiState(
            loading = false,
            overview = o,
            documents = o?.let { documentsFor(it, docs) }.orEmpty(),
            checklist = list.filter { it.tripId == tripId },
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

    /** Trip-wide documents plus those on its flights, stays and plans, labelled by owner. */
    private fun documentsFor(o: TripOverview, docs: List<TravelDocument>): List<TripDocumentItem> {
        val flights = o.trip.flights.associate { it.flight.id to "Flight ${it.flight.label}" }
        val stays = o.trip.stays.associate { it.id to it.name }
        val plans = o.trip.plans.associate { it.id to it.title }
        return docs.mapNotNull { d ->
            when {
                d.flightId != null -> flights[d.flightId]?.let { TripDocumentItem(d, it) }
                d.stayId != null -> stays[d.stayId]?.let { TripDocumentItem(d, it) }
                d.planId != null -> plans[d.planId]?.let { TripDocumentItem(d, it) }
                d.tripId == tripId -> TripDocumentItem(d, null)
                else -> null
            }
        }.sortedWith(compareBy({ it.doc.kind.ordinal }, { it.doc.title.lowercase() }))
    }

    fun fileFor(doc: TravelDocument): java.io.File? = doc.file?.let(content::fileFor)

    // Packing / to-do list
    fun addItems(lines: List<Pair<String, String>>) = viewModelScope.launch { content.addChecklist(tripId, lines, state.value.checklist) }
    fun applyTemplate(t: PackingTemplate) = addItems(t.items)
    fun setChecked(id: Long, done: Boolean) = viewModelScope.launch { content.setChecked(id, done) }
    fun deleteItem(id: Long) = viewModelScope.launch { content.deleteItem(id) }
    fun clearChecked() = viewModelScope.launch { content.clearChecked(tripId) }
    fun uncheckAll() = viewModelScope.launch { content.uncheckAll(tripId) }

    fun rename(name: String) = viewModelScope.launch { trips.rename(tripId, name) }
    fun delete() = viewModelScope.launch { trips.delete(tripId) }
    fun addFlights(ids: List<Long>) = viewModelScope.launch { trips.addFlights(tripId, ids) }
    fun removeFlight(flightId: Long) = viewModelScope.launch { trips.assign(flightId, null) }
}
