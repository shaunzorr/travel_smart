package dev.waypoint.feature.flights.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.CopyableValue
import dev.waypoint.core.designsystem.component.CountdownText
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.RouteHeader
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.StatusPill
import dev.waypoint.core.designsystem.component.TimelineItem
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.FlightEvent
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.InboundFlight
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.ui.BookingDraft
import dev.waypoint.core.ui.BookingForm
import dev.waypoint.core.ui.TimeDisplay
import dev.waypoint.core.ui.label
import dev.waypoint.core.ui.rememberTimeDisplay
import java.time.Duration

@Composable
internal fun FlightDetailRoute(
    flightId: Long,
    onBack: () -> Unit,
    links: FlightDetailLinks,
    notice: String? = null,
    viewModel: FlightDetailViewModel = hiltViewModel<FlightDetailViewModel, FlightDetailViewModel.Factory>(
        key = "flight-$flightId",
        creationCallback = { it.create(flightId) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    LaunchedEffect(notice) { notice?.let(viewModel::showNotice) }
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    FlightDetailScreen(
        state = state,
        message = message,
        onMessageShown = viewModel::messageShown,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onSaveBooking = { draft -> viewModel.saveBooking(draft.toBooking(flightId, state.item?.booking)) },
        onDelete = viewModel::delete,
        onShare = viewModel::shareText,
        onAssignTrip = viewModel::assignTrip,
        onCreateTrip = viewModel::createTrip,
        nearestAirport = viewModel::nearestAirport,
        onTakeoff = viewModel::setManualTakeoff,
        links = links,
        fileFor = viewModel::fileFor,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FlightDetailScreen(
    state: FlightDetailUiState,
    message: String?,
    onMessageShown: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSaveBooking: (BookingDraft) -> Unit,
    onDelete: () -> Unit,
    onShare: () -> String?,
    onAssignTrip: (Long?) -> Unit,
    onCreateTrip: (String) -> Unit,
    nearestAirport: suspend (dev.waypoint.core.common.geo.LatLon) -> Pair<dev.waypoint.core.model.Airport, Double>?,
    onTakeoff: (java.time.Instant?) -> Unit,
    links: FlightDetailLinks,
    fileFor: (dev.waypoint.core.model.TravelDocument) -> java.io.File?,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var pickingTrip by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberHaptics()
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(message) {
        if (message != null) { snackbar.showSnackbar(message); onMessageShown() }
    }
    val item = state.item
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(item?.flight?.label ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (item?.flight?.isHistorical != true) {
                        IconButton(onClick = { haptics.tick(); onRefresh() }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
                    }
                    IconButton(onClick = { onShare()?.let { FlightActions.share(context, it) } }) { Icon(Icons.Rounded.Share, contentDescription = "Share status") }
                    IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit booking") }
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Add to calendar") },
                                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                                onClick = { menu = false; item?.let { FlightActions.addToCalendar(context, it) } },
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (item?.flight?.tripId != null) "Change trip" else "Add to trip") },
                                leadingIcon = { Icon(Icons.Rounded.Luggage, null) },
                                onClick = { menu = false; pickingTrip = true },
                            )
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Delete flight") },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        if (item == null) return@Scaffold
        val times = rememberTimeDisplay(state.use24Hour, state.homeZone)
        PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { if (!item.flight.isHistorical) onRefresh() }, modifier = Modifier.padding(padding).fillMaxSize()) {
            DetailContent(state, item, times, onCopied = { haptics.confirm() }, nearestAirport = nearestAirport, onTakeoff = onTakeoff, links = links, fileFor = fileFor)
        }
    }

    if (editing && item != null) {
        var draft by remember(item.booking) { mutableStateOf(BookingDraft.from(item.booking)) }
        ModalBottomSheet(onDismissRequest = { editing = false }, containerColor = WaypointTheme.colors.surface) {
            Column(Modifier.padding(horizontal = Spacing.screenGutter).padding(bottom = Spacing.xl)) {
                Text("Booking", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(Spacing.md))
                BookingForm(draft, { draft = it })
                Spacer(Modifier.height(Spacing.lg))
                Button(onClick = { haptics.confirm(); onSaveBooking(draft); editing = false }, modifier = Modifier.fillMaxWidth()) { Text("Save") }
            }
        }
    }
    if (pickingTrip && item != null) {
        TripPicker(state, onDismiss = { pickingTrip = false }, onAssign = { onAssignTrip(it); pickingTrip = false }, onCreate = { onCreateTrip(it); pickingTrip = false })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this flight?") },
            text = { Text("Its booking details, history and events are removed from this phone.") },
            confirmButton = { TextButton(onClick = { haptics.reject(); confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DetailContent(
    state: FlightDetailUiState,
    item: FlightWithBooking,
    times: TimeDisplay,
    onCopied: () -> Unit,
    nearestAirport: suspend (dev.waypoint.core.common.geo.LatLon) -> Pair<dev.waypoint.core.model.Airport, Double>?,
    onTakeoff: (java.time.Instant?) -> Unit,
    links: FlightDetailLinks,
    fileFor: (dev.waypoint.core.model.TravelDocument) -> java.io.File?,
) {
    val f = item.flight
    val live = f.live
    val status = StatusSummaries.of(live)
    LazyColumn(
        contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        modifier = Modifier.fillMaxSize(),
    ) {
        item("header") {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(f.label, style = MaterialTheme.typography.headlineSmall)
                        val sub = listOfNotNull(
                            f.operatingIdent?.let { "Operated by $it" },
                            f.codeshares.takeIf { it.isNotEmpty() }?.let { "Also ${it.joinToString()}" },
                        ).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
                    }
                    StatusPill(status)
                }
                Spacer(Modifier.height(Spacing.lg))
                val dep = live.departure.best
                val arr = live.arrival.best
                RouteHeader(
                    f.origin.code, f.origin.displayCity, f.destination.code, f.destination.displayCity,
                    if (dep != null && arr != null) Countdown.formatDuration(Duration.between(dep, arr)) else null,
                )
                if (dep != null && !live.hasDeparted && !live.isCancelled) {
                    Spacer(Modifier.height(Spacing.lg))
                    Overline("Departs in")
                    CountdownText(dep)
                } else if (arr != null && live.hasDeparted && !live.hasLanded) {
                    Spacer(Modifier.height(Spacing.lg))
                    Overline("Lands in")
                    CountdownText(arr)
                }
                dep?.let { d ->
                    val diff = dev.waypoint.core.common.time.ZoneMath.offsetDifference(f.origin.timeZone, f.destination.timeZone, d)
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        if (diff.isZero) "${f.destination.displayCity} is on the same time as ${f.origin.displayCity}"
                        else "${f.destination.displayCity} is ${dev.waypoint.core.common.time.ZoneMath.describeOffset(diff).trimStart('+', '−')} ${if (diff.isNegative) "behind" else "ahead of"} ${f.origin.displayCity}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaypointTheme.colors.textSecondary,
                    )
                }
                f.lastPolledAt?.let {
                    Spacer(Modifier.height(Spacing.sm))
                    Text("Updated ${times.localWithDay(it, times.homeZone)}", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                }
            }
        }
        if (state.trip != null || state.connections.isNotEmpty()) {
            item("trip") { TripCard(state, f.id, times, links.openTrip) }
        }
        item("documents") { FlightDocumentsCard(state, f.id, links, fileFor) }
        state.geo?.let { g -> item("route") { RouteCard(f, g, state.useMiles, times, nearestAirport, onTakeoff) } }
        item("departure") {
            EndpointCard("Departure", f.origin, live.departure, live.departureTerminal, live.departureGate, belt = null, times = times, weather = state.weather.departure)
        }
        item("arrival") {
            EndpointCard("Arrival", f.destination, live.arrival, live.arrivalTerminal, live.arrivalGate, belt = live.baggageBelt, times = times, showDifference = true, weather = state.weather.arrival)
        }
        live.inbound?.let { inb -> item("inbound") { InboundCard(inb, f.origin, times) } }
        item("booking") {
            SectionCard(title = "My booking") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CopyableValue("Booking ref", item.booking?.bookingReference, onCopied = onCopied)
                    CopyableValue("Seat", item.booking?.seat, onCopied = onCopied)
                }
                Spacer(Modifier.height(Spacing.md))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    InfoTile("Cabin", item.booking?.cabinClass?.takeIf { it != dev.waypoint.core.model.CabinClass.UNKNOWN }?.label())
                    InfoTile("Seat type", item.booking?.seatType?.takeIf { it != SeatType.UNKNOWN }?.label())
                }
                item.booking?.notes?.let {
                    Spacer(Modifier.height(Spacing.md))
                    Overline("Notes")
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item.booking?.seat?.let { seat ->
            item("seatmap") { SeatMapCard(seat, state.aircraft, f.ident?.airlineIata) }
        }
        item("aircraft") {
            SectionCard(title = "Aircraft") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    InfoTile("Type", state.aircraft?.let { "${it.manufacturer} ${it.name}" } ?: live.aircraftType)
                    InfoTile("Registration", live.registration)
                }
                state.aircraft?.let {
                    Spacer(Modifier.height(Spacing.sm))
                    Text("Typical economy layout ${it.layout}", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                }
            }
        }
        if (state.events.isNotEmpty()) {
            item("timeline-title") { Overline("Timeline", modifier = Modifier.padding(top = Spacing.sm)) }
            itemsIndexed(state.events, key = { _, e -> "e" + e.id }) { i, e ->
                TimelineItem(e.message, times.localWithDay(e.occurredAt, times.homeZone), eventColor(e), isLast = i == state.events.lastIndex)
            }
        }
        if (f.isHistorical) {
            item("historical") {
                Text("Logged flight — counted in stats, never tracked.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
            }
        } else if (f.isManualEntry && f.providerRefs.providerFlightId == null) {
            item("manual") {
                Text(
                    "Added manually. Live status will be attempted from 48 h before departure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun EndpointCard(
    title: String,
    airport: AirportPoint,
    t: EventTimes,
    terminal: String?,
    gate: String?,
    belt: String?,
    times: TimeDisplay,
    showDifference: Boolean = false,
    weather: dev.waypoint.core.model.WeatherForecast? = null,
) {
    SectionCard(title = title) {
        Text(airport.name ?: airport.displayCity, style = MaterialTheme.typography.titleSmall, color = WaypointTheme.colors.textSecondary)
        Spacer(Modifier.height(Spacing.sm))
        val best = t.best
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(best?.let { times.local(it, airport.timeZone) } ?: "—", style = WaypointTextStyles.time)
                best?.let { Text(times.day(it, airport.timeZone), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary) }
                best?.let { b -> times.homeLine(b, airport.timeZone)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary) } }
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                val label = when {
                    t.actual != null -> "Actual"
                    t.estimated != null && t.estimated != t.scheduled -> "Estimated"
                    else -> "Scheduled"
                }
                Overline(label)
                if (t.scheduled != null && best != null && t.scheduled != best) {
                    Text(
                        "Sched ${times.local(t.scheduled!!, airport.timeZone)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaypointTheme.colors.textTertiary,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InfoTile("Terminal", terminal)
            InfoTile("Gate", gate)
            if (belt != null || title == "Arrival") InfoTile("Belt", belt)
        }
        weather?.let {
            Spacer(Modifier.height(Spacing.sm))
            WeatherLine(it, if (title == "Arrival") "On arrival" else "At departure")
        }
        if (showDifference && best != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(times.differenceLine(best, airport.timeZone, airport.displayCity), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
}

@Composable
private fun InboundCard(inb: InboundFlight, myOrigin: AirportPoint, times: TimeDisplay) {
    SectionCard(title = "Where's my plane", accent = WaypointTheme.colors.inbound) {
        val from = inb.originCity ?: inb.originCode ?: "its previous stop"
        val headline = when {
            inb.hasLanded -> "Arrived at ${myOrigin.code}"
            inb.hasDeparted -> "In the air from $from"
            else -> "Waiting to leave $from"
        }
        Text(headline, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InfoTile("Inbound", inb.ident)
            InfoTile(if (inb.hasLanded) "Landed" else "ETA", inb.arrival.best?.let { times.local(it, myOrigin.timeZone) })
            val late = inb.arrival.delay?.toMinutes()?.takeIf { it >= 5 }
            InfoTile("Running", late?.let { "+${it}m" } ?: "on time", valueColor = if (late != null) WaypointTheme.colors.statusMinorDelay else WaypointTheme.colors.statusOnTime)
        }
    }
}

@Composable
private fun eventColor(e: FlightEvent) = when (e.type) {
    FlightEventType.CANCELLED, FlightEventType.DIVERTED -> WaypointTheme.colors.statusCancelled
    FlightEventType.DELAY, FlightEventType.INBOUND_DELAYED -> WaypointTheme.colors.statusMinorDelay
    FlightEventType.ARRIVAL_DELAY -> WaypointTheme.colors.statusArrivingLate
    FlightEventType.EARLY, FlightEventType.LANDED, FlightEventType.BAGGAGE_BELT -> WaypointTheme.colors.statusOnTime
    FlightEventType.INBOUND_DEPARTED, FlightEventType.INBOUND_LANDED, FlightEventType.AIRCRAFT_SWAP -> WaypointTheme.colors.inbound
    else -> WaypointTheme.colors.accent
}
