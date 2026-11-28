package dev.waypoint.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    onClick: (() -> Unit)? = null,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = WaypointTheme.colors.surface)
    val border = BorderStroke(androidx.compose.ui.unit.Dp.Hairline, accent?.copy(alpha = 0.5f) ?: WaypointTheme.colors.outline)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
            if (title != null) {
                Overline(title, color = accent ?: WaypointTheme.colors.textTertiary)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = Spacing.sm))
            }
            content()
        }
    }
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), colors = colors, border = border, shape = MaterialTheme.shapes.large, content = body)
    } else {
        Card(modifier = modifier.fillMaxWidth(), colors = colors, border = border, shape = MaterialTheme.shapes.large, content = body)
    }
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = WaypointTheme.colors.textTertiary) {
    Text(text.uppercase(), style = WaypointTextStyles.overline, color = color, modifier = modifier)
}

/** Label over value, e.g. GATE / 12. Shows an em dash for unknown values rather than hiding the slot. */
@Composable
fun InfoTile(label: String, value: String?, modifier: Modifier = Modifier, valueColor: Color = WaypointTheme.colors.textPrimary) {
    Column(modifier) {
        Overline(label)
        Text(
            value ?: "—",
            style = MaterialTheme.typography.titleLarge,
            color = if (value == null) WaypointTheme.colors.textTertiary else valueColor,
        )
    }
}
