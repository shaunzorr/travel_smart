package dev.waypoint.feature.trips.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.StayPlace
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Form building blocks shared by the stay, plan and document editors. */
internal val FORM_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

internal fun clockText(t: LocalTime, h24: Boolean): String =
    t.format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", Locale.getDefault()))

/** Date button + optional time button. [typical] is shown greyed when no time is set. */
@Composable
internal fun DateTimeRow(date: LocalDate?, time: LocalTime?, typical: LocalTime?, use24Hour: Boolean, onDate: () -> Unit, onTime: () -> Unit, datePlaceholder: String = "Pick a date") {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedButton(onClick = onDate, modifier = Modifier.weight(1.6f)) { Text(date?.format(FORM_DATE) ?: datePlaceholder, maxLines = 1) }
        OutlinedButton(onClick = onTime, modifier = Modifier.weight(1f)) {
            Text(
                time?.let { clockText(it, use24Hour) } ?: typical?.let { "~" + clockText(it, use24Hour) } ?: "Add time",
                color = if (time == null) WaypointTheme.colors.textTertiary else Color.Unspecified,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatePickDialog(initial: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit, onClear: (() -> Unit)? = null) {
    val ds = rememberDatePickerState(initialSelectedDateMillis = (initial ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                ds.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = {
            if (onClear != null) TextButton(onClick = { onClear(); onDismiss() }) { Text("Clear") }
            else TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) { DatePicker(ds) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickDialog(title: String, initial: LocalTime, use24Hour: Boolean, onDismiss: () -> Unit, onPick: (LocalTime?) -> Unit) {
    val tp = rememberTimePickerState(initial.hour, initial.minute, use24Hour)
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(tp.hour, tp.minute)); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onPick(null); onDismiss() }) { Text("No time") } },
    ) { TimePicker(tp) }
}

/** City (and so time zone) from the trip's places. */
@Composable
internal fun PlacePicker(selected: StayPlace?, places: List<StayPlace>, onPick: (StayPlace) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Overline("City (sets the time zone)")
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(selected?.city ?: "Choose", modifier = Modifier.weight(1f))
                    Text(selected?.zone?.id ?: "", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                places.forEach { p -> DropdownMenuItem(text = { Text(p.city) }, onClick = { onPick(p); open = false }) }
            }
        }
    }
}
