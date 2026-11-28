package dev.waypoint.feature.addflight

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable data object AddFlightDestination

fun NavGraphBuilder.addFlightScreen(onDone: (Long) -> Unit, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    composable<AddFlightDestination> { AddFlightRoute(onDone = onDone, onBack = onBack, onOpenSettings = onOpenSettings) }
}
