package dev.waypoint.feature.trips.list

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.data.repository.TripOverview
import dev.waypoint.core.designsystem.component.EmptyState
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.feature.trips.components.FlightPickerSheet
import dev.waypoint.feature.trips.components.ImportBookingAction
import dev.waypoint.feature.trips.components.TripFormat
import java.time.LocalDate

@Composable
internal fun TripsRoute(onBack: () -> Unit, onOpenTrip: (Long) -> Unit, onImport: (List<String>, String?) -> Unit, vm: TripsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.created.collect(onOpenTrip) }
    TripsScreen(state, onBack, onOpenTrip, vm::create, onImport)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripsScreen(
    state: TripsUiState,
    onBack: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onCreate: (String, List<Long>) -> Unit,
    onImport: (List<String>, String?) -> Unit = { _, _ -> },
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Trips") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { if (state.canImport) ImportBookingAction(onImport) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("New trip") })
        },
    ) { padding ->
        if (!state.loading && state.current.isEmpty() && state.past.isEmpty()) {
            EmptyState(
                Icons.Rounded.Luggage,
                "No trips yet",
                "Group flights and stays into a trip to see the whole journey: dates, layovers, where you sleep each night, distance and a map.",
                Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (state.current.isNotEmpty()) {
                    item("h-current") { Overline("Upcoming", Modifier.padding(top = Spacing.sm)) }
                    items(state.current, key = { it.id }) { TripListCard(it, state.useMiles, state.today) { onOpenTrip(it.id) } }
                }
                if (state.past.isNotEmpty()) {
                    item("h-past") { Overline("Past", Modifier.padding(top = Spacing.lg)) }
                    items(state.past, key = { it.id }) { TripListCard(it, state.useMiles, state.today) { onOpenTrip(it.id) } }
                }
            }
        }
    }
    if (creating) {
        FlightPickerSheet(
            title = "New trip",
            choices = state.choices,
            askName = true,
            confirmLabel = "Create trip",
            allowEmpty = true,
            onDismiss = { creating = false },
            onConfirm = { name, ids -> onCreate(name, ids); creating = false },
        )
    }
}

@Composable
private fun TripListCard(o: TripOverview, miles: Boolean, today: LocalDate, onClick: () -> Unit) {
    val s = o.summary
    val accent = if (s.phase == TripPhase.IN_PROGRESS) WaypointTheme.colors.statusInAir else null
    SectionCard(onClick = onClick, accent = accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                TripFormat.phase(s, today),
                style = MaterialTheme.typography.labelLarge,
                color = accent ?: if (s.phase == TripPhase.UPCOMING) WaypointTheme.colors.textPrimary else WaypointTheme.colors.textTertiary,
            )
        }
        Text(
            listOfNotNull(TripFormat.dates(s.start, s.end), TripFormat.days(s.days)).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = WaypointTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(Spacing.sm))
        o.trip.stays.firstOrNull { it.isTonight(today) }?.let { t ->
            Text("Tonight: ${t.name}", style = MaterialTheme.typography.titleSmall, color = WaypointTheme.colors.statusInAir, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column {
            if (s.route.isNotEmpty()) Text(s.route, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(TripFormat.statsLine(s, miles), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
}
