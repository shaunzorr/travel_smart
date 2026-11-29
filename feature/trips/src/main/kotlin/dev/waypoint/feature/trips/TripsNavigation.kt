package dev.waypoint.feature.trips

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.waypoint.feature.trips.detail.TripDetailRoute
import dev.waypoint.feature.trips.list.TripsRoute
import dev.waypoint.feature.trips.stay.StayEditRoute
import kotlinx.serialization.Serializable

@Serializable data object TripsDestination

@Serializable data class TripDetailDestination(val tripId: Long)

/** [stayId] 0 = new stay. */
@Serializable data class StayEditDestination(val tripId: Long, val stayId: Long = 0)

fun NavGraphBuilder.tripsScreens(
    onBack: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onOpenFlight: (Long) -> Unit,
    onEditStay: (tripId: Long, stayId: Long) -> Unit,
) {
    composable<TripsDestination> { TripsRoute(onBack = onBack, onOpenTrip = onOpenTrip) }
    composable<TripDetailDestination> { TripDetailRoute(onBack = onBack, onOpenFlight = onOpenFlight, onEditStay = onEditStay) }
    composable<StayEditDestination> { StayEditRoute(onDone = onBack) }
}
