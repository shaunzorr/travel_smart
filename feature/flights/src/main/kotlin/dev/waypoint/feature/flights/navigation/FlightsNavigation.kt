package dev.waypoint.feature.flights.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.waypoint.feature.flights.detail.FlightDetailRoute
import dev.waypoint.feature.flights.home.HomeRoute
import kotlinx.serialization.Serializable

@Serializable data object HomeDestination

@Serializable data class FlightDetailDestination(val flightId: Long)

fun NavGraphBuilder.flightsScreens(
    onAddFlight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlight: (Long) -> Unit,
    onBack: () -> Unit,
) {
    composable<HomeDestination> {
        HomeRoute(onAddFlight = onAddFlight, onOpenSettings = onOpenSettings, onOpenFlight = onOpenFlight)
    }
    composable<FlightDetailDestination> { entry ->
        FlightDetailRoute(flightId = entry.toRoute<FlightDetailDestination>().flightId, onBack = onBack)
    }
}
