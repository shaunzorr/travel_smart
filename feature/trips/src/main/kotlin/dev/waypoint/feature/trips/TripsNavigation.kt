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

/** What the trip screens ask the app to open. */
class TripsNavigator(
    val back: () -> Unit,
    val openTrip: (Long) -> Unit,
    val openFlight: (Long) -> Unit,
    val editStay: (tripId: Long, stayId: Long) -> Unit,
    /** Hand picked files / pasted text to the importer (Claude reads them). */
    val importBooking: (uris: List<String>, text: String?) -> Unit,
)

fun NavGraphBuilder.tripsScreens(nav: TripsNavigator) {
    composable<TripsDestination> { TripsRoute(onBack = nav.back, onOpenTrip = nav.openTrip, onImport = nav.importBooking) }
    composable<TripDetailDestination> { TripDetailRoute(nav) }
    composable<StayEditDestination> { StayEditRoute(onDone = nav.back) }
}
