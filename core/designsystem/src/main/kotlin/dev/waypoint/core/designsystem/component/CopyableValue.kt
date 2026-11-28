package dev.waypoint.core.designsystem.component

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme
import kotlinx.coroutines.launch

/** Booking ref / seat: big monospace value, tap copies with a haptic tick. Works fully offline. */
@Composable
fun CopyableValue(label: String, value: String?, modifier: Modifier = Modifier, onCopied: () -> Unit = {}) {
    val clipboard = LocalClipboard.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Column(
        modifier.clickable(enabled = value != null) {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, value)))
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onCopied()
            }
        },
    ) {
        Overline(label)
        Text(
            value ?: "—",
            style = if (value != null) WaypointTextStyles.mono else MaterialTheme.typography.titleLarge,
            color = if (value != null) WaypointTheme.colors.textPrimary else WaypointTheme.colors.textTertiary,
        )
    }
}
