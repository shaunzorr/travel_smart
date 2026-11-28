package dev.waypoint.feature.flights.logbook

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.EmptyState
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.FlightWithBooking
import java.time.format.DateTimeFormatter

@Composable
internal fun LogbookRoute(onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onAddPast: () -> Unit, vm: LogbookViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LogbookScreen(state, onBack, onOpenFlight, onAddPast)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogbookScreen(state: LogbookUiState, onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onAddPast: () -> Unit) {
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Logbook") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAddPast, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("Log past flight") })
        },
    ) { padding ->
        if (!state.loading && state.byYear.isEmpty()) {
            EmptyState(Icons.Rounded.History, "No past flights yet", "Log flights you've already taken to build up your stats. Manual entry is free.", Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = 96.dp)) {
            state.byYear.forEach { (year, flights) ->
                item(key = "y$year") {
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.lg, bottom = Spacing.sm), verticalAlignment = Alignment.Bottom) {
                        Text("$year", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        Overline("${flights.size} flight" + if (flights.size == 1) "" else "s")
                    }
                }
                items(flights, key = { it.flight.id }) { item -> LogRow(item) { onOpenFlight(item.flight.id) } }
            }
        }
    }
}

private val DAY = DateTimeFormatter.ofPattern("d MMM")

@Composable
private fun LogRow(item: FlightWithBooking, onClick: () -> Unit) {
    val f = item.flight
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            // Fixed width so every route lines up regardless of "8 Aug" vs "28 Nov".
            Text(f.localDepartureDate.format(DAY), style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary, maxLines = 1, modifier = Modifier.width(56.dp))
            Column(Modifier.weight(1f)) {
                Text("${f.origin.code} → ${f.destination.code}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${f.origin.displayCity} → ${f.destination.displayCity}",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textTertiary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(f.ident?.display ?: "—", style = MaterialTheme.typography.bodyMedium)
                Text(listOfNotNull(f.live.aircraftType, item.booking?.seat).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
            }
        }
        HorizontalDivider(color = WaypointTheme.colors.outline)
    }
}
