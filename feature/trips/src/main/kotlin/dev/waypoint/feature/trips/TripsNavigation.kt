package dev.waypoint.feature.trips

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.waypoint.feature.trips.detail.TripDetailRoute
import dev.waypoint.feature.trips.document.DocumentEditRoute
import dev.waypoint.feature.trips.list.TripsRoute
import dev.waypoint.feature.trips.plan.PlanEditRoute
import dev.waypoint.feature.trips.stay.StayEditRoute
import kotlinx.serialization.Serializable

@Serializable data object TripsDestination

@Serializable data class TripDetailDestination(val tripId: Long)

/** [stayId] 0 = new stay. */
@Serializable data class StayEditDestination(val tripId: Long, val stayId: Long = 0)

/** [planId] 0 = new plan. */
@Serializable data class PlanEditDestination(val tripId: Long, val planId: Long = 0)

/**
 * Add ([documentId] 0) or edit a document. Pass the owner it should start attached to: a trip,
 * or a flight/stay/plan (0 = not set). Opened from trips and from a flight's screen.
 */
@Serializable
data class DocumentEditDestination(
    val tripId: Long = 0,
    val flightId: Long = 0,
    val stayId: Long = 0,
    val planId: Long = 0,
    val documentId: Long = 0,
)

/** What the trip screens ask the app to open. */
class TripsNavigator(
    val back: () -> Unit,
    val openTrip: (Long) -> Unit,
    val openFlight: (Long) -> Unit,
    val editStay: (tripId: Long, stayId: Long) -> Unit,
    val editPlan: (tripId: Long, planId: Long) -> Unit,
    val editDocument: (DocumentEditDestination) -> Unit,
    /** Hand picked files / pasted text to the importer (Claude reads them). */
    val importBooking: (uris: List<String>, text: String?) -> Unit,
)

fun NavGraphBuilder.tripsScreens(nav: TripsNavigator) {
    composable<TripsDestination> { TripsRoute(onBack = nav.back, onOpenTrip = nav.openTrip, onImport = nav.importBooking) }
    composable<TripDetailDestination> { TripDetailRoute(nav) }
    composable<StayEditDestination> { StayEditRoute(onDone = nav.back) }
    composable<PlanEditDestination> { PlanEditRoute(onDone = nav.back) }
    composable<DocumentEditDestination> { DocumentEditRoute(onDone = nav.back) }
}
