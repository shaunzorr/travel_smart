package dev.waypoint.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.waypoint.core.designsystem.theme.Radii
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.status.StatusSummary
import dev.waypoint.core.domain.status.StatusTone

@Composable
fun StatusTone.color(): Color {
    val c = WaypointTheme.colors
    return when (this) {
        StatusTone.NEUTRAL -> c.statusNeutral
        StatusTone.ON_TIME -> c.statusOnTime
        StatusTone.ARRIVING_LATE -> c.statusArrivingLate
        StatusTone.MINOR_DELAY -> c.statusMinorDelay
        StatusTone.MAJOR_DELAY -> c.statusMajorDelay
        StatusTone.CANCELLED -> c.statusCancelled
        StatusTone.IN_AIR -> c.statusInAir
        StatusTone.DONE -> c.statusNeutral
    }
}

@Composable
fun StatusPill(summary: StatusSummary, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(summary.tone.color(), label = "status")
    Row(
        modifier = modifier
            .background(tint.copy(alpha = 0.14f), RoundedCornerShape(Radii.pill))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(tint, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(summary.label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
