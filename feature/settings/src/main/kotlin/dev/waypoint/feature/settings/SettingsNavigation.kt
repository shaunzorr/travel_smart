package dev.waypoint.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.waypoint.feature.settings.notifications.NotificationsRoute
import kotlinx.serialization.Serializable

@Serializable data object SettingsDestination

@Serializable data object NotificationsDestination

fun NavGraphBuilder.settingsScreen(onBack: () -> Unit, onOpenNotifications: () -> Unit) {
    composable<SettingsDestination> { SettingsRoute(onBack = onBack, onOpenNotifications = onOpenNotifications) }
    composable<NotificationsDestination> { NotificationsRoute(onBack = onBack) }
}
