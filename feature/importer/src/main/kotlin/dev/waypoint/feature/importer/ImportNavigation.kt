package dev.waypoint.feature.importer

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Shared or picked content to read: content URIs (as strings) and/or text. */
@Serializable data class ImportDestination(val uris: List<String> = emptyList(), val text: String? = null)

fun NavGraphBuilder.importScreen(onBack: () -> Unit, onDone: (tripId: Long) -> Unit, onOpenSettings: () -> Unit) {
    composable<ImportDestination> { ImportRoute(onBack, onDone, onOpenSettings) }
}
