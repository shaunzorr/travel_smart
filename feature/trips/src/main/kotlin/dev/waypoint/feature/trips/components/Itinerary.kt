package dev.waypoint.feature.trips.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Commute
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.StatusPill
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.domain.trips.Connections
import dev.waypoint.core.domain.trips.GapKind
import dev.waypoint.core.domain.trips.TripGap
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.ui.TimeDisplay
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM")

/** One flight in the itinerary: date, route, times in airport-local time, live status. */
@Composable
internal fun LegRow(item: FlightWithBooking, times: TimeDisplay, isNext: Boolean, onOpen: () -> Unit, onRemove: () -> Unit) {
    val f = item.flight
    val cancelled = f.live.isCancelled
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                f.localDepartureDate.format(DAY) + if (isNext) "  ·  Next" else "",
                style = MaterialTheme.typography.labelMedium,
                color = if (isNext) WaypointTheme.colors.statusInAir else WaypointTheme.colors.textTertiary,
            )
            Text(
                "${f.origin.code} → ${f.destination.code}",
                style = MaterialTheme.typography.titleMedium,
                textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            )
            legTimes(item, times)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary, maxLines = 1)
            }
            Text(
                listOfNotNull(f.label, item.booking?.seat?.let { "Seat $it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${f.origin.displayCity} → ${f.destination.displayCity}",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StatusPill(StatusSummaries.of(f.live))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Leg options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Open flight") }, onClick = { menu = false; onOpen() })
                DropdownMenuItem(text = { Text("Remove from trip") }, onClick = { menu = false; onRemove() })
            }
        }
    }
}

/** "8:30 AM – 9:50 AM", with "+1" when it lands on a later local date. Airport-local times. */
private fun legTimes(item: FlightWithBooking, times: TimeDisplay): String? {
    val f = item.flight
    val dep = f.live.departure.best ?: return null
    val arr = f.live.arrival.best ?: return times.local(dep, f.origin.timeZone)
    val days = java.time.temporal.ChronoUnit.DAYS.between(
        dep.atZone(f.origin.timeZone).toLocalDate(),
        arr.atZone(f.destination.timeZone).toLocalDate(),
    )
    val plus = when { days > 0 -> " +$days"; days < 0 -> " $days"; else -> "" }
    return "${times.local(dep, f.origin.timeZone)} – ${times.local(arr, f.destination.timeZone)}$plus"
}

/** What happens between two legs: a layover, a stay, or a change of airport. */
@Composable
internal fun GapRow(gap: TripGap) {
    val c = WaypointTheme.colors
    val (icon, text, color) = when (gap.kind) {
        GapKind.CONNECTION -> {
            val d = gap.duration
            val missed = d != null && d.isNegative
            val tight = d != null && d < Connections.DEFAULT_TIGHT
            Triple(
                Icons.Rounded.Schedule,
                when {
                    d == null -> "Connection in ${gap.arrivedAt.displayCity}"
                    missed -> "Connection in ${gap.arrivedAt.displayCity} looks missed (${Countdown.formatDuration(d)} short)"
                    else -> "${Countdown.formatDuration(d)} connection in ${gap.arrivedAt.displayCity}" + if (tight) " · tight" else ""
                },
                when { missed -> c.statusCancelled; tight -> c.statusMinorDelay; else -> c.textSecondary },
            )
        }
        GapKind.STAY -> Triple(Icons.Rounded.Hotel, stay(gap), c.textSecondary)
        GapKind.OVERLAND -> Triple(
            Icons.Rounded.Commute,
            "${gap.arrivedAt.code} → ${gap.departsFrom.code} on the ground" +
                // With a booked stay the nights show on the stay itself.
                if (gap.stayIds.isEmpty()) " · " + stay(gap).replaceFirstChar { it.lowercase() } else "",
            c.textSecondary,
        )
    }
    GapLine(icon, text, color)
}

private fun stay(gap: TripGap): String {
    val where = gap.arrivedAt.displayCity
    val n = gap.nights
    return when {
        n != null && n > 0 -> "${if (n == 1) "1 night" else "$n nights"} in $where"
        gap.duration != null -> "${Countdown.formatDuration(gap.duration!!)} in $where"
        else -> "Time in $where"
    }
}

@Composable
private fun GapLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Box(Modifier.width(Spacing.sm))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
