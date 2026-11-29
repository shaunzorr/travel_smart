package dev.waypoint.feature.trips.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.data.repository.TripOverview
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.TimelineEntry
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.core.domain.trips.TripTimeline
import dev.waypoint.core.ui.TimeDisplay
import dev.waypoint.core.ui.map.FlightMap
import dev.waypoint.core.ui.rememberTimeDisplay
import dev.waypoint.feature.trips.components.FlightPickerSheet
import dev.waypoint.feature.trips.components.GapRow
import dev.waypoint.feature.trips.components.LegRow
import dev.waypoint.feature.trips.components.StayRow
import dev.waypoint.feature.trips.components.TripFormat

@Composable
internal fun TripDetailRoute(onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onEditStay: (Long, Long) -> Unit, vm: TripDetailViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) onBack() }
    TripDetailScreen(
        state = state,
        onBack = onBack,
        onOpenFlight = onOpenFlight,
        onRename = vm::rename,
        onDelete = vm::delete,
        onAddFlights = vm::addFlights,
        onRemoveFlight = vm::removeFlight,
        onEditStay = { stayId -> state.overview?.let { onEditStay(it.id, stayId) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripDetailScreen(
    state: TripDetailUiState,
    onBack: () -> Unit,
    onOpenFlight: (Long) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onAddFlights: (List<Long>) -> Unit,
    onRemoveFlight: (Long) -> Unit,
    onEditStay: (stayId: Long) -> Unit,
) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val o = state.overview
    val times = rememberTimeDisplay(state.use24Hour, state.homeZone)

    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text(o?.name ?: "Trip", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (o != null) {
                        IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Rename trip") }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Add flights") }, onClick = { menu = false; adding = true })
                            DropdownMenuItem(text = { Text("Add stay") }, onClick = { menu = false; onEditStay(0) })
                            DropdownMenuItem(text = { Text("Delete trip") }, onClick = { menu = false; confirmDelete = true })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        if (o == null) return@Scaffold
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item("summary") { SummaryCard(o, state) }
            state.map?.let { m ->
                item("map") { FlightMap(points = m.points, routes = m.routes, labels = m.labels, height = 240.dp, padDegrees = 6.0) }
            }
            item("itinerary") { ItineraryCard(o, times, state.today, onOpenFlight, onRemoveFlight, onEditStay, onAddFlights = { adding = true }) }
            if (o.summary.airborneEstimated) {
                item("note") {
                    Text(
                        "Some flight times are estimated from distance until the flights have actual or scheduled times.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaypointTheme.colors.textTertiary,
                    )
                }
            }
        }
    }

    if (renaming && o != null) RenameDialog(o.name, onDismiss = { renaming = false }) { onRename(it); renaming = false }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete trip?") },
            text = { Text("The trip and its stays are removed. Its flights stay in Waypoint, just ungrouped.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = WaypointTheme.colors.statusCancelled) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (adding) {
        FlightPickerSheet(
            title = "Add flights to ${o?.name ?: "trip"}",
            choices = state.choices,
            askName = false,
            confirmLabel = "Add",
            onDismiss = { adding = false },
            onConfirm = { _, ids -> onAddFlights(ids); adding = false },
        )
    }
}

@Composable
private fun SummaryCard(o: TripOverview, state: TripDetailUiState) {
    val s = o.summary
    SectionCard(accent = if (s.phase == TripPhase.IN_PROGRESS) WaypointTheme.colors.statusInAir else null) {
        Text(TripFormat.phase(s, state.today), style = MaterialTheme.typography.labelLarge, color = if (s.phase == TripPhase.IN_PROGRESS) WaypointTheme.colors.statusInAir else WaypointTheme.colors.textSecondary)
        Text(TripFormat.dates(s.start, s.end) ?: "No dates", style = MaterialTheme.typography.headlineSmall)
        TripFormat.days(s.days)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary) }
        o.trip.stays.firstOrNull { it.isTonight(state.today) }?.let { t ->
            Spacer(Modifier.height(Spacing.sm))
            Text("Tonight: ${t.name}", style = MaterialTheme.typography.titleMedium, color = WaypointTheme.colors.statusInAir)
        }
        if (s.route.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Text(s.route, style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(Modifier.fillMaxWidth()) {
            InfoTile("Flights", "${s.legs - s.cancelledLegs}", Modifier.weight(1f))
            InfoTile("Distance", s.distanceKm.takeIf { it > 0 }?.let { TripFormat.distance(it, state.useMiles) }, Modifier.weight(1.4f))
        }
        Spacer(Modifier.height(Spacing.md))
        Row(Modifier.fillMaxWidth()) {
            InfoTile("In the air", s.airborne.takeIf { !it.isZero }?.let(Countdown::formatDuration), Modifier.weight(1f))
            InfoTile("Countries", s.countryCodes.size.takeIf { it > 0 }?.toString(), Modifier.weight(1.4f))
        }
        if (s.stays > 0) {
            Spacer(Modifier.height(Spacing.md))
            Row(Modifier.fillMaxWidth()) {
                InfoTile("Stays", "${s.stays}", Modifier.weight(1f))
                InfoTile("Nights booked", "${s.stayNights}" + (s.days?.let { d -> " of ${(d - 1).coerceAtLeast(0)}" } ?: ""), Modifier.weight(1.4f))
            }
        }
        if (s.cancelledLegs > 0) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "${s.cancelledLegs} cancelled leg" + (if (s.cancelledLegs == 1) "" else "s") + " not counted",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.statusCancelled,
            )
        }
    }
}

@Composable
private fun ItineraryCard(
    o: TripOverview,
    times: TimeDisplay,
    today: java.time.LocalDate,
    onOpenFlight: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onEditStay: (Long) -> Unit,
    onAddFlights: () -> Unit,
) {
    val byFlight = o.trip.flights.associateBy { it.flight.id }
    val entries = TripTimeline.build(o.trip.legs.map { it.flight }, o.summary, o.trip.stays)
    SectionCard(title = "Itinerary") {
        if (entries.isEmpty()) {
            Text("Nothing here yet. Add the flights and places you're staying.", style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary)
        }
        entries.forEachIndexed { i, e ->
            when (e) {
                is TimelineEntry.Leg -> {
                    val id = e.flight.id
                    if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
                    byFlight[id]?.let { l ->
                        LegRow(l, times, isNext = id == o.summary.nextLegId && o.summary.phase != TripPhase.COMPLETED, onOpen = { onOpenFlight(id) }, onRemove = { onRemove(id) })
                    }
                }
                is TimelineEntry.Ground -> GapRow(e.gap)
                is TimelineEntry.Lodging -> {
                    if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
                    StayRow(e.stay, times, today) { onEditStay(e.stay.id) }
                }
            }
        }
        Row(Modifier.padding(top = Spacing.sm)) {
            TextButton(onClick = onAddFlights) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.padding(start = Spacing.xs))
                Text("Add flights")
            }
            TextButton(onClick = { onEditStay(0) }) {
                Icon(Icons.Rounded.Hotel, contentDescription = null)
                Spacer(Modifier.padding(start = Spacing.xs))
                Text("Add stay")
            }
        }
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename trip") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Trip name") }) },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
