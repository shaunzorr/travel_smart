package dev.waypoint.feature.scan

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.waypoint.core.bcbp.BoardingPassLeg
import kotlinx.serialization.Serializable

@Serializable data object ScanDestination

/** [onLeg] hands one scanned leg to the add-flight flow (the app wires the edge). */
fun NavGraphBuilder.scanScreen(onBack: () -> Unit, onLeg: (BoardingPassLeg) -> Unit, onAdded: (Long, String?) -> Unit) {
    composable<ScanDestination> { ScanRoute(onBack = onBack, onLeg = onLeg, onAdded = onAdded) }
}
