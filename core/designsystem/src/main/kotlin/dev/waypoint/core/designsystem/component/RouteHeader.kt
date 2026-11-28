package dev.waypoint.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme

/** PER ──✈── MNL with cities underneath and a duration label. */
@Composable
fun RouteHeader(
    originCode: String,
    originCity: String,
    destinationCode: String,
    destinationCity: String,
    middleLabel: String?,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(originCode, style = WaypointTextStyles.airportCode)
            Text(originCity, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1f).padding(horizontal = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(24.dp)) {
                HorizontalDivider(color = WaypointTheme.colors.outline)
                Icon(
                    Icons.Rounded.Flight,
                    contentDescription = null,
                    tint = WaypointTheme.colors.accent,
                    modifier = Modifier.size(20.dp).rotate(90f),
                )
            }
            if (middleLabel != null) {
                Text(middleLabel, style = MaterialTheme.typography.labelSmall, color = WaypointTheme.colors.textTertiary)
            }
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(destinationCode, style = WaypointTextStyles.airportCode, textAlign = TextAlign.End)
            Text(destinationCity, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
        }
    }
}

@Composable
fun SpacedRow(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, content = content)
}
