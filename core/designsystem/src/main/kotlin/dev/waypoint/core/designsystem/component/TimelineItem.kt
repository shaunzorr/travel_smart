package dev.waypoint.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme

@Composable
fun TimelineItem(message: String, timestamp: String, dotColor: Color, isLast: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.height(IntrinsicSize.Min)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.size(10.dp).background(dotColor, CircleShape))
            if (!isLast) Box(Modifier.width(1.dp).fillMaxHeight().padding(top = 2.dp).background(WaypointTheme.colors.outline))
        }
        Column(Modifier.padding(start = Spacing.md, bottom = Spacing.lg)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Text(timestamp, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
}
