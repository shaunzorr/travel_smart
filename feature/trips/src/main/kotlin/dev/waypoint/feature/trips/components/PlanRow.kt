package dev.waypoint.feature.trips.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Attractions
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.PlanKind
import dev.waypoint.core.ui.TimeDisplay
import dev.waypoint.core.ui.documents.DocumentIntents
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM")

internal fun PlanKind.icon(): ImageVector = when (this) {
    PlanKind.CAR_RENTAL -> Icons.Rounded.DirectionsCar
    PlanKind.TRAIN -> Icons.Rounded.Train
    PlanKind.BUS -> Icons.Rounded.DirectionsBus
    PlanKind.FERRY -> Icons.Rounded.DirectionsBoat
    PlanKind.TRANSFER -> Icons.Rounded.LocalTaxi
    PlanKind.ACTIVITY -> Icons.Rounded.Attractions
    PlanKind.RESTAURANT -> Icons.Rounded.Restaurant
    PlanKind.EVENT -> Icons.Rounded.Event
    PlanKind.OTHER -> Icons.Rounded.TravelExplore
}

/** A car hire, train, tour or dinner in the itinerary. Tap to edit; menu for maps, call, booking. */
@Composable
internal fun PlanRow(plan: Plan, times: TimeDisplay, documentCount: Int, onEdit: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val c = WaypointTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.size(36.dp).background(c.statusOnTime.copy(alpha = 0.14f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(plan.kind.icon(), contentDescription = plan.kind.label, tint = c.statusOnTime, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            val start = plan.startDate.format(DAY) + (plan.startTime?.let { " · " + times.local(plan.startAt, plan.timeZone) } ?: "")
            val end = plan.endDate?.let { e ->
                (if (e != plan.startDate) " → " + e.format(DAY) else " →") + (plan.endTime?.let { " " + times.local(plan.endAt!!, plan.timeZone) } ?: "")
            }.orEmpty()
            Text(start + end, style = MaterialTheme.typography.labelMedium, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(plan.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val where = listOfNotNull(plan.location, plan.endLocation).joinToString(" → ")
            if (where.isNotEmpty()) Text(where, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            listOfNotNull(plan.confirmation?.let { "Conf. $it" }, documentCount.takeIf { it > 0 }?.let { if (it == 1) "1 document" else "$it documents" })
                .joinToString(" · ").takeIf { it.isNotEmpty() }
                ?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textTertiary) }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Plan options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                plan.location?.let { a -> DropdownMenuItem(text = { Text("Open in Maps") }, onClick = { menu = false; openUri(context, "geo:0,0?q=" + Uri.encode(a)) }) }
                plan.phone?.let { p -> DropdownMenuItem(text = { Text("Call") }, onClick = { menu = false; DocumentIntents.call(context, p) }) }
                plan.link?.let { l -> DropdownMenuItem(text = { Text("Open booking") }, onClick = { menu = false; openUri(context, if (l.contains("://")) l else "https://$l") }) }
                plan.confirmation?.let { cf -> DropdownMenuItem(text = { Text("Copy confirmation") }, onClick = { menu = false; DocumentIntents.copy(context, "Confirmation", cf) }) }
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
            }
        }
    }
}

internal fun openUri(context: android.content.Context, uri: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
