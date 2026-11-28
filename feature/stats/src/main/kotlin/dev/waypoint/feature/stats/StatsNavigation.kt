package dev.waypoint.feature.stats

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

@Serializable data object StatsDestination

@Serializable data class RecapDestination(val year: Int)

fun NavGraphBuilder.statsScreen(onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onOpenLogbook: () -> Unit, onOpenRecap: (Int) -> Unit) {
    composable<StatsDestination> { StatsRoute(onBack, onOpenFlight, onOpenLogbook, onOpenRecap) }
    composable<RecapDestination> { RecapRoute(it.toRoute<RecapDestination>().year, onBack) }
}
