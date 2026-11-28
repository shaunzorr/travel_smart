package dev.waypoint.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Named haptics for key actions so feel is consistent app-wide. */
class WaypointHaptics internal constructor(private val perform: (HapticFeedbackType) -> Unit) {
    fun confirm() = perform(HapticFeedbackType.Confirm)
    fun reject() = perform(HapticFeedbackType.Reject)
    fun tick() = perform(HapticFeedbackType.SegmentTick)
    fun longPress() = perform(HapticFeedbackType.LongPress)
}

@Composable
fun rememberHaptics(): WaypointHaptics {
    val h = LocalHapticFeedback.current
    return WaypointHaptics { h.performHapticFeedback(it) }
}
