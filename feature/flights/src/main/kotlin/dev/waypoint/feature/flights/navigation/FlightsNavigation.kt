package dev.waypoint.feature.flights.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.waypoint.feature.flights.detail.FlightDetailRoute
import dev.waypoint.feature.flights.home.HomeRoute
import dev.waypoint.feature.flights.logbook.LogbookRoute
import kotlinx.serialization.Serializable

@Serializable data object HomeDestination

/** [notice] is shown once on arrival, e.g. "Already had PR224 — added seat 45J". */
@Serializable data class FlightDetailDestination(val flightId: Long, val notice: String? = null)

@Serializable data object LogbookDestination

fun NavGraphBuilder.flightsScreens(
    onAddFlight: () -> Unit,
    onAddPastFlight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlight: (Long) -> Unit,
    onOpenLogbook: () -> Unit,
    onOpenStats: () -> Unit,
    onBack: () -> Unit,
) {
    composable<HomeDestination> {
        HomeRoute(onAddFlight = onAddFlight, onOpenSettings = onOpenSettings, onOpenFlight = onOpenFlight, onOpenLogbook = onOpenLogbook, onOpenStats = onOpenStats)
    }
    composable<LogbookDestination> {
        LogbookRoute(onBack = onBack, onOpenFlight = onOpenFlight, onAddPast = onAddPastFlight)
    }
    composable<FlightDetailDestination> { entry ->
        val dest = entry.toRoute<FlightDetailDestination>()
        FlightDetailRoute(flightId = dest.flightId, notice = dest.notice, onBack = onBack)
    }
}
