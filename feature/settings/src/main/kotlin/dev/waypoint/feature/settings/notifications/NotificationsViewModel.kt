package dev.waypoint.feature.settings.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.model.NotificationGroup
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotificationsUiState(val loading: Boolean = true, val prefs: NotificationSettings = NotificationSettings())

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val tracking: TrackingController,
) : ViewModel() {
    val state: StateFlow<NotificationsUiState> = settings.settings
        .map { NotificationsUiState(loading = false, prefs = it.notifications) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationsUiState())

    fun set(kind: NotificationKind, on: Boolean) = save(state.value.prefs.with(kind, on))
    fun setGroup(group: NotificationGroup, on: Boolean) = save(state.value.prefs.withGroup(group, on))

    /** Re-plans so reminder alarms and the live countdown follow the switch immediately. */
    private fun save(p: NotificationSettings) = viewModelScope.launch {
        settings.setNotifications(p)
        tracking.reschedule()
    }
}
