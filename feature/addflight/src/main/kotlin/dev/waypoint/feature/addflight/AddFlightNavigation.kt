package dev.waypoint.feature.addflight

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/**
 * [past] opens straight into logbook mode (date defaults to yesterday). The prefill fields come
 * from a scanned boarding pass; when [flightNumber] and [date] are set the lookup runs at once.
 */
@Serializable
data class AddFlightDestination(
    val past: Boolean = false,
    val flightNumber: String? = null,
    /** ISO local date. */
    val date: String? = null,
    val seat: String? = null,
    val bookingReference: String? = null,
    /** CabinClass name. */
    val cabin: String? = null,
)

fun NavGraphBuilder.addFlightScreen(onDone: (Long, String?) -> Unit, onBack: () -> Unit, onOpenSettings: () -> Unit, onScan: () -> Unit) {
    composable<AddFlightDestination> { AddFlightRoute(onDone = onDone, onBack = onBack, onOpenSettings = onOpenSettings, onScan = onScan) }
}
