package dev.waypoint.feature.flights.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.EmptyState
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.ui.rememberTimeDisplay

@Composable
internal fun HomeRoute(
    onAddFlight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlight: (Long) -> Unit,
    onOpenLogbook: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenTrips: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(state, onAddFlight, onOpenSettings, onOpenFlight, onOpenLogbook, onOpenStats, onOpenTrips, viewModel::refresh)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    state: HomeUiState,
    onAddFlight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlight: (Long) -> Unit,
    onOpenLogbook: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenTrips: () -> Unit,
    onRefresh: () -> Unit,
) {
    val times = rememberTimeDisplay(state.use24Hour, state.homeZone)
    val haptics = rememberHaptics()
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Waypoint", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onOpenTrips) { Icon(Icons.Rounded.Luggage, contentDescription = "Trips") }
                    IconButton(onClick = onOpenStats) { Icon(Icons.Rounded.Insights, contentDescription = "Stats") }
                    IconButton(onClick = onOpenLogbook) { Icon(Icons.Rounded.History, contentDescription = "History") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { haptics.tick(); onAddFlight() },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add flight") },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { haptics.tick(); onRefresh() },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            if (!state.loading && state.upcoming.isEmpty() && state.recent.isEmpty() && state.pastCount == 0) {
                EmptyState(
                    icon = Icons.Rounded.FlightTakeoff,
                    title = "No flights yet",
                    body = "Add an upcoming flight by number and date, or log past ones (pick a past date) for your stats. Everything stays on this phone.",
                    action = { Button(onClick = onAddFlight) { Text("Add your first flight") } },
                )
                return@PullToRefreshBox
            }
            LazyColumn(
                contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = 96.dp()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!state.hasApiKey) {
                    item(key = "nokey") {
                        Banner("No AeroAPI key", "Live tracking is off until you add your FlightAware key.", "Add key", onOpenSettings)
                    }
                } else if (state.budgetLevel != BudgetLevel.NORMAL) {
                    item(key = "budget") {
                        val exhausted = state.budgetLevel == BudgetLevel.EXHAUSTED
                        Banner(
                            if (exhausted) "API budget used up" else "API budget at 80 %",
                            if (exhausted) "Polling stopped. One catch-up per flight after landing still runs." else "Polling intervals are doubled to save money.",
                            "Budget",
                            onOpenSettings,
                        )
                    }
                }
                items(state.upcoming, key = { it.flight.id }) { item ->
                    FlightCard(item, times, onClick = { onOpenFlight(item.flight.id) }, modifier = Modifier.animateItem(), context = state.context[item.flight.id], showLogo = state.showLogos, airlineName = state.airlineNames[item.flight.id])
                }
                if (state.upcoming.isEmpty() && state.recent.isEmpty()) {
                    item(key = "none-upcoming") {
                        Text("No upcoming flights.", style = MaterialTheme.typography.bodyLarge, color = WaypointTheme.colors.textSecondary, modifier = Modifier.padding(top = Spacing.lg))
                    }
                }
                if (state.recent.isNotEmpty()) {
                    item(key = "recent-header") { Overline("Landed", modifier = Modifier.padding(top = Spacing.lg)) }
                    items(state.recent, key = { "r" + it.flight.id }) { item ->
                        FlightCard(item, times, onClick = { onOpenFlight(item.flight.id) }, compact = true, modifier = Modifier.animateItem(), showLogo = state.showLogos, airlineName = state.airlineNames[item.flight.id])
                    }
                }
                if (state.pastCount > 0) {
                    item(key = "history-link") {
                        TextButton(onClick = onOpenLogbook, modifier = Modifier.padding(top = Spacing.sm)) {
                            Text(if (state.pastCount == 1) "1 past flight in History ›" else "${state.pastCount} past flights in History ›")
                        }
                    }
                }
            }
        }
    }
}

private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())

@Composable
private fun Banner(title: String, body: String, action: String, onAction: () -> Unit) {
    SectionCard(accent = WaypointTheme.colors.statusMinorDelay) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
        TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp())) { Text(action) }
    }
}
