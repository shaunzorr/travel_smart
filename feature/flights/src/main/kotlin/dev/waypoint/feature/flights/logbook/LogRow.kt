package dev.waypoint.feature.flights.logbook

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.ui.TimeDisplay
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val DAY_NUM = DateTimeFormatter.ofPattern("d")
private val MONTH = DateTimeFormatter.ofPattern("MMM")
private val WEEKDAY = DateTimeFormatter.ofPattern("EEE")

/** Under this many minutes late counts as on time (the industry's 15-minute rule, as in Stats). */
private const val ON_TIME_MIN = 15L

/**
 * One past flight. Denser than a home card: date block, route and cities, local times with
 * aircraft and seat, then airline and how punctual it was; flight number, time and distance on
 * the right.
 */
@Composable
internal fun LogRow(e: LogEntry, times: TimeDisplay, miles: Boolean, onClick: () -> Unit) {
    val f = e.item.flight
    val c = WaypointTheme.colors
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm + 2.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            // Fixed-width date block so every route lines up.
            Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(f.localDepartureDate.format(DAY_NUM), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Text(f.localDepartureDate.format(MONTH), style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1)
                Text(f.localDepartureDate.format(WEEKDAY), style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1)
            }
            Column(Modifier.weight(1f)) {
                Text("${f.origin.code} → ${f.destination.code}", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    "${f.origin.displayCity} → ${f.destination.displayCity}",
                    style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                detailLine(e, times).takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val (status, tone) = punctuality(e)
                val airline = e.airline
                if (airline != null || status != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        airline?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
                        if (airline != null && status != null) Text("  ·  ", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                        status?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = tone ?: c.textTertiary, maxLines = 1) }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(f.ident?.display ?: "—", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                e.duration?.let { Text(Countdown.formatDuration(it), style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1) }
                e.distanceKm?.let { Text(distance(it, miles), style = MaterialTheme.typography.bodySmall, color = c.textTertiary, maxLines = 1) }
            }
        }
        HorizontalDivider(color = c.outline)
    }
}

/** "11:30 → 16:40 +1 · A321 · Seat 23A", actual times when known, each in its airport's zone. */
private fun detailLine(e: LogEntry, times: TimeDisplay): String {
    val f = e.item.flight
    val dep = f.live.departure.actual ?: f.live.departure.best
    val arr = f.live.arrival.actual ?: f.live.arrival.best
    val clock = if (dep != null && arr != null) {
        val days = ChronoUnit.DAYS.between(dep.atZone(f.origin.timeZone).toLocalDate(), arr.atZone(f.destination.timeZone).toLocalDate())
        "${times.local(dep, f.origin.timeZone)} → ${times.local(arr, f.destination.timeZone)}" + if (days > 0) " +$days" else ""
    } else null
    return listOfNotNull(clock, f.live.aircraftType, e.item.booking?.seat?.let { "Seat $it" }).joinToString(" · ")
}

@Composable
private fun punctuality(e: LogEntry): Pair<String?, Color?> {
    val c = WaypointTheme.colors
    if (e.item.flight.live.isCancelled) return "Cancelled" to c.statusCancelled
    if (e.item.flight.live.divertedTo != null) return "Diverted to ${e.item.flight.live.divertedTo}" to c.statusMajorDelay
    val d = e.arrivalDelayMin ?: return null to null
    return when {
        d < 0 -> "${-d} min early" to c.statusOnTime
        d < ON_TIME_MIN -> "On time" to c.statusOnTime
        d < 60 -> "$d min late" to c.statusMinorDelay
        else -> "${Countdown.formatDuration(java.time.Duration.ofMinutes(d))} late" to c.statusMajorDelay
    }
}

internal fun distance(km: Double, miles: Boolean): String =
    if (miles) String.format(Locale.US, "%,.0f mi", GeoMath.kmToMiles(km)) else String.format(Locale.US, "%,.0f km", km)
