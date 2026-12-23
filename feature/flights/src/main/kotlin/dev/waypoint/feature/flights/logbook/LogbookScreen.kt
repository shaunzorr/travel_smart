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
import androidx.compose.material.icons.rounded.Public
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
internal fun LogbookRoute(onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onAddPast: () -> Unit, onOpenPassport: () -> Unit, vm: LogbookViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LogbookScreen(state, onBack, onOpenFlight, onAddPast, onOpenPassport)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogbookScreen(state: LogbookUiState, onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onAddPast: () -> Unit, onOpenPassport: () -> Unit = {}) {
    val times = dev.waypoint.core.ui.rememberTimeDisplay(state.use24Hour, state.homeZone)
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("History") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { IconButton(onClick = onOpenPassport) { Icon(Icons.Rounded.Public, contentDescription = "Passport") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAddPast, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("Log past flight") })
        },
    ) { padding ->
        if (!state.loading && state.years.isEmpty()) {
            EmptyState(Icons.Rounded.History, "No past flights yet", "Log flights you've already taken to build up your stats. Manual entry is free.", Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = 96.dp)) {
            state.years.forEach { y ->
                item(key = "y${y.year}") {
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.lg, bottom = Spacing.xs), verticalAlignment = Alignment.Bottom) {
                        Text("${y.year}", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        Overline(
                            listOf(
                                "${y.entries.size} flight" + if (y.entries.size == 1) "" else "s",
                                y.distanceKm.takeIf { it > 0 }?.let { distance(it, state.useMiles) },
                            ).filterNotNull().joinToString(" · "),
                        )
                    }
                }
                items(y.entries, key = { it.item.flight.id }) { e -> LogRow(e, times, state.useMiles) { onOpenFlight(e.item.flight.id) } }
            }
        }
    }
}
