package dev.waypoint.feature.flights.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.data.repository.WeatherRepository
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.model.WeatherForecast
import dev.waypoint.core.data.repository.TripWithFlights
import dev.waypoint.core.domain.share.ShareText
import dev.waypoint.core.domain.trips.Connection
import dev.waypoint.core.domain.trips.Connections
import dev.waypoint.core.data.tracking.RefreshOutcome
import dev.waypoint.core.data.tracking.SkipReason
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.model.AircraftType
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.FlightEvent
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.ui.userMessage
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Airport coordinates for the map and position estimate. */
data class FlightGeo(val origin: LatLon, val destination: LatLon, val labels: List<dev.waypoint.core.ui.map.MapLabel> = emptyList())

data class EndpointWeather(val departure: WeatherForecast? = null, val arrival: WeatherForecast? = null)

data class FlightDetailUiState(
    val loading: Boolean = true,
    val item: FlightWithBooking? = null,
    val events: List<FlightEvent> = emptyList(),
    val aircraft: AircraftType? = null,
    val use24Hour: Boolean = false,
    val homeZone: ZoneId? = null,
    val refreshing: Boolean = false,
    val deleted: Boolean = false,
    val connections: List<Connection> = emptyList(),
    val trips: List<TripWithFlights> = emptyList(),
    val geo: FlightGeo? = null,
    val weather: EndpointWeather = EndpointWeather(),
    val useMiles: Boolean = false,
    /** Documents on this flight (boarding pass, e-ticket, receipt). */
    val documents: List<dev.waypoint.core.model.TravelDocument> = emptyList(),
) {
    val trip: TripWithFlights? get() = item?.flight?.tripId?.let { id -> trips.firstOrNull { it.trip.id == id } }
}

@HiltViewModel(assistedFactory = FlightDetailViewModel.Factory::class)
class FlightDetailViewModel @AssistedInject constructor(
    @Assisted private val flightId: Long,
    private val flights: FlightRepository,
    private val reference: ReferenceRepository,
    private val tripRepo: TripRepository,
    private val content: dev.waypoint.core.data.repository.TripContentRepository,
    private val weatherRepo: WeatherRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    settings: SettingsRepository,
    private val tracking: TrackingController,
) : ViewModel() {

    @AssistedFactory
    interface Factory { fun create(flightId: Long): FlightDetailViewModel }

    private val refreshing = MutableStateFlow(false)
    private val deleted = MutableStateFlow(false)
    private val geo = MutableStateFlow<FlightGeo?>(null)
    private val prefetched = java.util.concurrent.atomic.AtomicBoolean(false)
    private val weather = MutableStateFlow(EndpointWeather())
    private val _messages = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _messages.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val aircraft = flights.observeFlight(flightId)
        .map { it?.flight?.live?.aircraftType }
        .distinctUntilChanged()
        .flatMapLatest { code -> flowOf(reference.aircraftType(code)) }

    val state: StateFlow<FlightDetailUiState> = combine(
        flights.observeFlight(flightId),
        flights.observeEvents(flightId),
        aircraft,
        combine(settings.settings, settings.profile) { s, p -> s to p },
        combine(refreshing, deleted, flights.observeFlights(), tripRepo.observeTrips(), combine(geo, weather, content.observeDocuments()) { g, w, docs -> Triple(g, w, docs) }) { r, d, all, trips, gw ->
            Extras(r, d, all, trips, gw.first, gw.second, gw.third.filter { it.flightId == flightId })
        },
    ) { item, events, type, (s, p), x ->
        FlightDetailUiState(
            loading = false, item = item, events = events, aircraft = type,
            use24Hour = s.use24HourClock, homeZone = p.homeTimeZone,
            refreshing = x.refreshing, deleted = x.deleted,
            connections = Connections.forFlight(flightId, x.all.filterNot { it.flight.isHistorical }.map { it.flight }),
            trips = x.trips,
            geo = x.geo,
            weather = x.weather,
            useMiles = s.useMiles,
            documents = x.documents,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FlightDetailUiState())

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            _messages.value = when (val r = tracking.refresh(flightId)) {
                is RefreshOutcome.Updated -> if (r.newEvents == 0) "Up to date" else null
                is RefreshOutcome.Failed -> r.error.userMessage()
                is RefreshOutcome.Skipped -> when (r.reason) {
                    SkipReason.TOO_SOON -> "Just updated — try again in a minute"
                    SkipReason.BUDGET_EXHAUSTED -> "Monthly API budget used up"
                    SkipReason.NOT_TRACKABLE -> "This flight is no longer tracked"
                    SkipReason.NO_API_KEY -> "Add an AeroAPI key in Settings"
                }
            }
            refreshing.value = false
        }
    }

    fun saveBooking(booking: Booking) = viewModelScope.launch { flights.saveBooking(booking) }

    fun delete() = viewModelScope.launch {
        flights.delete(flightId)
        deleted.value = true
    }

    fun messageShown() { _messages.value = null }

    private var noticeShown = false
    fun showNotice(text: String) { if (!noticeShown) { noticeShown = true; _messages.value = text } }

    fun shareText(): String? = state.value.item?.flight?.let { ShareText.build(it, state.value.use24Hour) }

    fun setManualTakeoff(at: java.time.Instant?) = viewModelScope.launch { flights.setManualTakeoff(flightId, at) }

    fun assignTrip(tripId: Long?) = viewModelScope.launch { tripRepo.assign(flightId, tripId) }
    fun createTrip(name: String) = viewModelScope.launch { tripRepo.createAndAssign(name, flightId) }

    private data class Extras(
        val refreshing: Boolean,
        val deleted: Boolean,
        val all: List<FlightWithBooking>,
        val trips: List<TripWithFlights>,
        val geo: FlightGeo?,
        val weather: EndpointWeather,
        val documents: List<dev.waypoint.core.model.TravelDocument>,
    )

    fun fileFor(doc: dev.waypoint.core.model.TravelDocument): java.io.File? = doc.file?.let(content::fileFor)

    init {
        // Coordinates (offline) and weather (network, cached) once the flight is known; re-run
        // when times change so the forecast hour follows delays.
        viewModelScope.launch {
            flights.observeFlight(flightId)
                .map { it?.flight }
                .distinctUntilChanged { a, b -> a?.live?.departure?.best == b?.live?.departure?.best && a?.live?.arrival?.best == b?.live?.arrival?.best }
                .collect { f ->
                    if (f == null) return@collect
                    val o = reference.airport(f.origin.code)
                    val d = reference.airport(f.destination.code)
                    if (o != null && d != null) {
                        val cities = reference.majorCitiesAround(listOf(o.latitude, d.latitude), listOf(o.longitude, d.longitude))
                        geo.value = FlightGeo(
                            LatLon(o.latitude, o.longitude),
                            LatLon(d.latitude, d.longitude),
                            dev.waypoint.core.ui.map.MapLabels.build(listOf(o, d), cities),
                        )
                        // Sharp map tiles along the route, cached for the flight (offline in the air).
                        if (!f.isHistorical && !f.live.hasLanded && prefetched.compareAndSet(false, true)) {
                            launch { dev.waypoint.core.ui.map.GibsTiles.prefetchRoute(appContext, LatLon(o.latitude, o.longitude), LatLon(d.latitude, d.longitude)) }
                        }
                    }
                    if (!f.isHistorical && !f.live.hasLanded) {
                        weather.value = EndpointWeather(
                            departure = f.live.departure.best?.let { weatherRepo.forecast(f.origin, it) },
                            arrival = f.live.arrival.best?.let { weatherRepo.forecast(f.destination, it) },
                        )
                    }
                }
        }
    }

    /** "Near Darwin" for the estimated position; offline lookup in the bundled airport DB. */
    suspend fun nearestAirport(p: LatLon) = reference.nearestAirport(p.lat, p.lon)
}
