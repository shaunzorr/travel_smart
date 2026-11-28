package dev.waypoint.feature.flights.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.CountdownText
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.RouteHeader
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.StatusPill
import dev.waypoint.core.designsystem.component.color
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.ui.TimeDisplay
import dev.waypoint.core.ui.AirlineBadge
import androidx.compose.foundation.layout.width
import java.time.Duration

@Composable
internal fun FlightCard(
    item: FlightWithBooking,
    times: TimeDisplay,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    context: ContextLine? = null,
    showLogo: Boolean = false,
) {
    val f = item.flight
    val live = f.live
    val status = StatusSummaries.of(live)
    val dep = live.departure.best
    val arr = live.arrival.best
    val block = if (dep != null && arr != null) Countdown.formatDuration(Duration.between(dep, arr)) else null

    SectionCard(modifier = modifier, onClick = onClick, accent = if (live.isCancelled) status.tone.color() else null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AirlineBadge(
                (f.operatingIdent?.let { dev.waypoint.core.domain.ident.FlightIdentParser.parse(it)?.airlineIata } ?: f.ident?.airlineIata),
                showLogo = showLogo,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(f.label, style = MaterialTheme.typography.titleMedium)
                val date = dep?.let { times.day(it, f.origin.timeZone) } ?: f.localDepartureDate.toString()
                Text(
                    date + (f.operatingIdent?.let { " · operated by $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textSecondary,
                )
            }
            StatusPill(status)
        }
        Spacer(Modifier.height(Spacing.lg))
        RouteHeader(f.origin.code, f.origin.displayCity, f.destination.code, f.destination.displayCity, block)
        if (!compact && dep != null && !live.hasDeparted && !live.isCancelled) {
            Spacer(Modifier.height(Spacing.lg))
            Overline("Departs in")
            CountdownText(dep)
        }
        Spacer(Modifier.height(Spacing.md))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InfoTile("Departs", dep?.let { times.local(it, f.origin.timeZone) }, Modifier.weight(1.3f))
            InfoTile("Terminal", live.departureTerminal, Modifier.weight(1f))
            InfoTile("Gate", live.departureGate, Modifier.weight(0.8f))
        }
        val b = item.booking
        if (!compact && (b?.seat != null || b?.bookingReference != null)) {
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth()) {
                InfoTile("Seat", b.seat, Modifier.weight(1.3f))
                InfoTile("Booking ref", b.bookingReference, Modifier.weight(1.8f))
            }
        }
        if (context != null && !compact) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                context.text,
                style = MaterialTheme.typography.bodySmall,
                color = if (context.warning) WaypointTheme.colors.statusMinorDelay else WaypointTheme.colors.textSecondary,
            )
        }
        if (live.inbound != null && !live.hasDeparted && !compact) {
            Spacer(Modifier.height(Spacing.md))
            HorizontalDivider(color = WaypointTheme.colors.outline)
            Spacer(Modifier.height(Spacing.sm))
            val inb = live.inbound!!
            val eta = inb.arrival.best?.let { times.local(it, f.origin.timeZone) }
            val label = when {
                inb.hasLanded -> "Your plane is here (${inb.ident})"
                inb.hasDeparted -> "Your plane is on its way from ${inb.originCity ?: inb.originCode} · lands ${eta ?: "—"}"
                else -> "Your plane departs ${inb.originCity ?: inb.originCode} as ${inb.ident}"
            }
            Text(label, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.inbound)
        }
    }
}
