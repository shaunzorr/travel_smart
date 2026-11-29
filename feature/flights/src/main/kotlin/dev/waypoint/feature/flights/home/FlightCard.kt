package dev.waypoint.feature.flights.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.common.time.ZoneMath
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.StatusPill
import dev.waypoint.core.designsystem.component.color
import dev.waypoint.core.designsystem.component.rememberNow
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.ui.AirlineBadge
import dev.waypoint.core.ui.TimeDisplay
import java.time.Duration

/**
 * Compact boarding-pass style card:
 *  [logo] PR218 · Philippine Airlines            [status]
 *  11:55 PM          ——✈—— 5h 25m          5:20 AM +1
 *  PER Perth                                MNL Manila
 *  Perth Airport                       Ninoy Aquino Intl
 *  Departs in 2h 14m                              Seat 23A
 *  Terminal 1 · Gate 52
 */
@Composable
internal fun FlightCard(
    item: FlightWithBooking,
    times: TimeDisplay,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    context: ContextLine? = null,
    showLogo: Boolean = false,
    airlineName: String? = null,
) {
    val f = item.flight
    val live = f.live
    val status = StatusSummaries.of(live)
    val dep = live.departure.best
    val arr = live.arrival.best
    val block = if (dep != null && arr != null) Countdown.formatDuration(Duration.between(dep, arr)) else null

    SectionCard(modifier = modifier, onClick = onClick, accent = if (live.isCancelled) status.tone.color() else null) {
        // Header: airline + flight + status
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val airlineCode = f.operatingIdent?.let { FlightIdentParser.parse(it)?.airlineIata } ?: f.ident?.airlineIata
            AirlineBadge(airlineCode, showLogo = showLogo, size = 30.dp)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    f.label + (airlineName?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    (dep?.let { times.day(it, f.origin.timeZone) } ?: f.localDepartureDate.toString()) +
                        (f.operatingIdent?.let { " · operated by $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textTertiary,
                    maxLines = 1,
                )
            }
            StatusPill(status)
        }
        Spacer(Modifier.height(Spacing.md))

        // Route: both ends with times, codes, cities and airport names
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Endpoint(f.origin, dep?.let { times.local(it, f.origin.timeZone) }, dayShift = null, alignEnd = false, modifier = Modifier.weight(1f))
            Column(Modifier.padding(top = 4.dp).width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(16.dp)) {
                    HorizontalDivider(color = WaypointTheme.colors.outline)
                    Icon(Icons.Rounded.Flight, null, tint = WaypointTheme.colors.accent, modifier = Modifier.size(16.dp).rotate(90f))
                }
                block?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = WaypointTheme.colors.textTertiary) }
            }
            val shift = if (dep != null && arr != null) ZoneMath.dayShift(dep, f.origin.timeZone, arr, f.destination.timeZone) else 0
            Endpoint(f.destination, arr?.let { times.local(it, f.destination.timeZone) }, dayShift = shift.takeIf { it != 0L }, alignEnd = true, modifier = Modifier.weight(1f))
        }

        if (!compact) {
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Countdown(item, Modifier.weight(1f))
                item.booking?.seat?.let { Text("Seat $it", style = MaterialTheme.typography.titleSmall, color = WaypointTheme.colors.textPrimary) }
            }
            val where = listOfNotNull(
                live.departureTerminal?.let { "Terminal $it" },
                live.departureGate?.let { "Gate $it" },
            ).joinToString(" · ")
            if (where.isNotEmpty()) {
                Text(where, style = MaterialTheme.typography.labelLarge, color = WaypointTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            context?.let {
                Text(
                    it.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (it.warning) WaypointTheme.colors.statusMinorDelay else WaypointTheme.colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            live.inbound?.takeIf { !live.hasDeparted }?.let { inb ->
                val eta = inb.arrival.best?.let { times.local(it, f.origin.timeZone) }
                Text(
                    when {
                        inb.hasLanded -> "Your plane is here (${inb.ident})"
                        inb.hasDeparted -> "Your plane is inbound from ${inb.originCity ?: inb.originCode} · lands $eta"
                        else -> "Your plane leaves ${inb.originCity ?: inb.originCode} as ${inb.ident}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.inbound,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Endpoint(a: AirportPoint, time: String?, dayShift: Long?, alignEnd: Boolean, modifier: Modifier) {
    val align = if (alignEnd) Alignment.End else Alignment.Start
    val textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
    Column(modifier, horizontalAlignment = align) {
        Row(verticalAlignment = Alignment.Top) {
            Text(time ?: "—", style = WaypointTextStyles.time)
            dayShift?.let { Text((if (it > 0) "+" else "") + it, style = MaterialTheme.typography.labelSmall, color = WaypointTheme.colors.accent) }
        }
        Text("${a.code} ${a.displayCity}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = textAlign)
        a.name?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = textAlign)
        }
    }
}

@Composable
private fun Countdown(item: FlightWithBooking, modifier: Modifier) {
    val live = item.flight.live
    val now = rememberNow()
    val dep = live.departure.best
    val arr = live.arrival.best
    val departed = live.hasDeparted || item.flight.manualTakeoffAt != null
    val landing = dev.waypoint.core.domain.position.PositionEstimator.times(live, item.flight.manualTakeoffAt)?.second
        ?.plus(dev.waypoint.core.domain.position.PositionEstimator.TAXI_IN) ?: arr
    val text = when {
        live.isCancelled -> null
        live.hasLanded -> "Landed"
        departed && landing != null -> "Lands in " + Countdown.format(Duration.between(now, landing))
        dep != null && dep.isAfter(now) -> "Departs in " + Countdown.format(Duration.between(now, dep))
        dep != null -> "Departing"
        else -> null
    }
    Text(text ?: "", style = MaterialTheme.typography.titleSmall, color = WaypointTheme.colors.accent, maxLines = 1, modifier = modifier)
}

