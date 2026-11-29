package dev.waypoint.feature.trips.components

import android.content.ClipData
import android.content.Context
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
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Cottage
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.People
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
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StayKind
import dev.waypoint.core.ui.TimeDisplay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM")
private val DAY_ONLY = DateTimeFormatter.ofPattern("EEE d")

/** "Thu 10 – Mon 14 Dec", or "Mon 28 Dec – Sat 2 Jan" across months. */
private fun range(s: Stay): String =
    if (s.checkIn.month == s.checkOut.month && s.checkIn.year == s.checkOut.year) "${s.checkIn.format(DAY_ONLY)} – ${s.checkOut.format(DAY)}"
    else "${s.checkIn.format(DAY)} – ${s.checkOut.format(DAY)}"

internal fun StayKind.icon(): ImageVector = when (this) {
    StayKind.HOTEL -> Icons.Rounded.Hotel
    StayKind.RENTAL -> Icons.Rounded.Apartment
    StayKind.HOSTEL -> Icons.Rounded.Bed
    StayKind.FRIENDS -> Icons.Rounded.People
    StayKind.OTHER -> Icons.Rounded.Cottage
}

/** A stay in the itinerary. Tap to edit; the menu has the things you need at the front desk. */
@Composable
internal fun StayRow(stay: Stay, times: TimeDisplay, today: LocalDate, onEdit: () -> Unit) {
    val context = LocalContext.current
    val tonight = stay.isTonight(today)
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier.size(36.dp).background(WaypointTheme.colors.statusInAir.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(stay.kind.icon(), contentDescription = stay.kind.label, tint = WaypointTheme.colors.statusInAir, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(
                (if (tonight) "Tonight · " else "") + range(stay) + if (tonight) "" else " · " + TripFormat.nights(stay.nights),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                color = if (tonight) WaypointTheme.colors.statusInAir else WaypointTheme.colors.textTertiary,
            )
            Text(stay.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            listOfNotNull(
                stay.checkInTime?.let { "Check-in " + times.local(stay.checkInAt, stay.timeZone) },
                stay.checkOutTime?.let { "Check-out " + times.local(stay.checkOutAt, stay.timeZone) },
            ).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            listOfNotNull(stay.confirmation?.let { "Conf. $it" }, stay.address).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Stay options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                stay.address?.let { a -> DropdownMenuItem(text = { Text("Open in Maps") }, onClick = { menu = false; context.open("geo:0,0?q=" + Uri.encode(a)) }) }
                stay.phone?.let { p -> DropdownMenuItem(text = { Text("Call") }, onClick = { menu = false; context.startSafely(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(p)))) }) }
                stay.link?.let { l -> DropdownMenuItem(text = { Text("Open booking") }, onClick = { menu = false; context.open(if (l.contains("://")) l else "https://$l") }) }
                stay.confirmation?.let { c -> DropdownMenuItem(text = { Text("Copy confirmation") }, onClick = { menu = false; context.copy(c) }) }
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
            }
        }
    }
}

private fun Context.open(uri: String) = startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))

private fun Context.startSafely(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun Context.copy(text: String) {
    val cm = getSystemService(android.content.ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Confirmation", text))
}
