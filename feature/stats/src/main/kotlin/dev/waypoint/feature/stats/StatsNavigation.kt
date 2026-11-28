package dev.waypoint.feature.stats

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable data object StatsDestination

fun NavGraphBuilder.statsScreen(onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onOpenLogbook: () -> Unit) {
    composable<StatsDestination> { StatsRoute(onBack, onOpenFlight, onOpenLogbook) }
}
