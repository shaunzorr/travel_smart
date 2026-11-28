package dev.waypoint.feature.addflight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.Airport
import dev.waypoint.core.ui.BookingForm
import java.time.LocalTime

@Composable
internal fun ManualStep(state: AddFlightUiState, vm: AddFlightViewModel) {
    val m = state.manual
    OutlinedTextField(
        value = m.flightNumber,
        onValueChange = { vm.onManual(m.copy(flightNumber = it.uppercase().take(8))) },
        label = { Text(if (state.isPast) "Flight number (optional)" else "Flight number") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        modifier = Modifier.fillMaxWidth(),
    )
    AirportField("From", m.origin, state.airportResults, vm::searchAirports) { vm.onManual(m.copy(origin = it)) }
    AirportField("To", m.destination, state.airportResults, vm::searchAirports) { vm.onManual(m.copy(destination = it)) }
    DateButton(state.date, vm::onDate)
    if (state.isPast) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("I know the times", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = m.timesKnown, onCheckedChange = { vm.onManual(m.copy(timesKnown = it)) })
        }
        if (!m.timesKnown) {
            Text("Flight time will be estimated from distance for stats.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
    if (!state.isPast || m.timesKnown) Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
        TimeField("Departs (local)", m.departureTime, state.use24Hour, Modifier.weight(1f)) { vm.onManual(m.copy(departureTime = it)) }
        TimeField("Arrives (local)", m.arrivalTime, state.use24Hour, Modifier.weight(1f)) { vm.onManual(m.copy(arrivalTime = it)) }
    }
    if (!state.isPast || m.timesKnown) Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        listOf(0, 1, 2).forEach { d ->
            FilterChip(selected = m.arrivalDayOffset == d, onClick = { vm.onManual(m.copy(arrivalDayOffset = d)) }, label = { Text(if (d == 0) "Same day" else "+$d day") })
        }
    }
    if (state.isPast) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = m.aircraftType,
                onValueChange = { vm.onManual(m.copy(aircraftType = it.uppercase().take(4))) },
                label = { Text("Aircraft (A321, B789…)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = m.registration,
                onValueChange = { vm.onManual(m.copy(registration = it.uppercase().take(10))) },
                label = { Text("Registration") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.weight(1f),
            )
        }
    }
    Overline("Booking")
    BookingForm(state.booking, vm::onBooking)
    state.error?.let { Text(it, color = WaypointTheme.colors.statusCancelled) }
    Button(onClick = vm::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) { Text("Save flight") }
    if (state.isPast) {
        androidx.compose.material3.OutlinedButton(onClick = vm::saveAndAddAnother, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Text("Save & add another")
        }
        state.lastSavedLabel?.let { Text("Saved $it ✓", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.statusOnTime) }
    }
}

/** Type-ahead over the bundled airport database (offline, free). */
@Composable
private fun AirportField(label: String, selected: Airport?, results: List<Airport>, onQuery: (String) -> Unit, onPick: (Airport) -> Unit) {
    var query by rememberSaveable(selected?.code) { mutableStateOf(selected?.let { "${it.code} · ${it.city ?: it.name}" } ?: "") }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; open = true; onQuery(it) },
            label = { Text(label) },
            placeholder = { Text("PER, Perth…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (open && results.isNotEmpty()) {
            results.take(6).forEach { a ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text("${a.code} · ${a.city ?: ""}", style = MaterialTheme.typography.bodyLarge)
                            Text(a.name, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                        }
                    },
                    onClick = { onPick(a); query = "${a.code} · ${a.city ?: a.name}"; open = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, time: LocalTime, is24h: Boolean, modifier: Modifier, onPick: (LocalTime) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) {
        Column {
            Overline(label)
            Text(time.toString(), style = MaterialTheme.typography.titleLarge)
        }
    }
    if (open) {
        val s = rememberTimePickerState(time.hour, time.minute, is24h)
        TimePickerDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            confirmButton = { TextButton(onClick = { onPick(LocalTime.of(s.hour, s.minute)); open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { TimePicker(s) }
    }
}
