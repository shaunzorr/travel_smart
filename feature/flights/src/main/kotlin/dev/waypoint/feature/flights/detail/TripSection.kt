package dev.waypoint.feature.flights.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.Connections
import dev.waypoint.core.ui.TimeDisplay
import java.time.format.DateTimeFormatter

private val D = DateTimeFormatter.ofPattern("d MMM")

@Composable
internal fun TripCard(state: FlightDetailUiState, flightId: Long, times: TimeDisplay, onOpenTrip: (Long) -> Unit) {
    val trip = state.trip
    SectionCard(title = trip?.trip?.name ?: "Connection", onClick = trip?.let { t -> { onOpenTrip(t.trip.id) } }) {
        if (trip != null) {
            val legs = trip.legs
            val index = legs.indexOfFirst { it.flight.id == flightId }
            Text(
                "Leg ${index + 1} of ${legs.size}" + (trip.startDate?.let { s -> " · ${s.format(D)} – ${trip.endDate?.format(D)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = WaypointTheme.colors.textSecondary,
            )
            legs.forEach { l ->
                val f = l.flight
                Text(
                    (if (f.id == flightId) "▸ " else "   ") + "${f.label}  ${f.origin.code} → ${f.destination.code}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (f.id == flightId) WaypointTheme.colors.textPrimary else WaypointTheme.colors.textTertiary,
                )
            }
            Text("Open trip ›", style = MaterialTheme.typography.labelLarge, color = WaypointTheme.colors.statusInAir, modifier = Modifier.padding(top = Spacing.sm))
            if (state.connections.isNotEmpty()) Spacer(Modifier.height(Spacing.md))
        }
        state.connections.forEach { c ->
            val tight = c.isTight(Connections.DEFAULT_TIGHT)
            val color = when {
                c.isMissed -> WaypointTheme.colors.statusCancelled
                tight -> WaypointTheme.colors.statusMinorDelay
                else -> WaypointTheme.colors.statusOnTime
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp())) {
                Overline(if (c.outbound.id == flightId) "Connecting from ${c.inbound.label}" else "Connecting to ${c.outbound.label}")
                Text(
                    when {
                        c.isMissed -> "Connection at ${c.airportCode} looks missed (${Countdown.formatDuration(c.time)} short)"
                        else -> "${Countdown.formatDuration(c.time)} at ${c.airportCode}" + if (tight) " · tight connection" else ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = color,
                )
                Text(
                    "Arrive ${c.inbound.live.arrival.best?.let { times.local(it, c.inbound.destination.timeZone) } ?: "—"} · depart ${c.outbound.live.departure.best?.let { times.local(it, c.outbound.origin.timeZone) } ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textTertiary,
                )
            }
        }
    }
}

@Composable
internal fun TripPicker(state: FlightDetailUiState, onDismiss: () -> Unit, onAssign: (Long?) -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trip") },
        text = {
            Column {
                state.trips.forEach { t ->
                    TextButton(onClick = { onAssign(t.trip.id) }) {
                        Text(t.trip.name + (t.startDate?.let { " · ${it.format(D)}" } ?: ""))
                    }
                }
                if (state.item?.flight?.tripId != null) TextButton(onClick = { onAssign(null) }) { Text("Remove from trip") }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("New trip name") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())
