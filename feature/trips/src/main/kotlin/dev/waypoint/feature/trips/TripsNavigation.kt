package dev.waypoint.feature.trips

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.waypoint.feature.trips.detail.TripDetailRoute
import dev.waypoint.feature.trips.list.TripsRoute
import kotlinx.serialization.Serializable

@Serializable data object TripsDestination

@Serializable data class TripDetailDestination(val tripId: Long)

fun NavGraphBuilder.tripsScreens(onBack: () -> Unit, onOpenTrip: (Long) -> Unit, onOpenFlight: (Long) -> Unit) {
    composable<TripsDestination> { TripsRoute(onBack = onBack, onOpenTrip = onOpenTrip) }
    composable<TripDetailDestination> { TripDetailRoute(onBack = onBack, onOpenFlight = onOpenFlight) }
}
