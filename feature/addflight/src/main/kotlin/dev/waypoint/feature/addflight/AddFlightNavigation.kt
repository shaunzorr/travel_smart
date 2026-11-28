package dev.waypoint.feature.addflight

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** [past] opens straight into logbook mode (date defaults to yesterday). */
@Serializable data class AddFlightDestination(val past: Boolean = false)

fun NavGraphBuilder.addFlightScreen(onDone: (Long) -> Unit, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    composable<AddFlightDestination> { AddFlightRoute(onDone = onDone, onBack = onBack, onOpenSettings = onOpenSettings) }
}
