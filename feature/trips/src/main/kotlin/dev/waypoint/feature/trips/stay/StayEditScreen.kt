package dev.waypoint.feature.trips.stay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StayKind
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun StayEditRoute(onDone: () -> Unit, vm: StayEditViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    StayEditScreen(state, onBack = onDone, onEdit = vm::edit, onCheckIn = vm::setCheckIn, onSave = vm::save, onDelete = vm::delete)
}

private val DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

private enum class Picker { CHECK_IN_DATE, CHECK_OUT_DATE, CHECK_IN_TIME, CHECK_OUT_TIME }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StayEditScreen(
    state: StayEditUiState,
    onBack: () -> Unit,
    onEdit: ((StayForm) -> StayForm) -> Unit,
    onCheckIn: (LocalDate) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val f = state.form
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "Add stay" else "Edit stay") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (!state.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete stay") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StayKind.entries.forEach { k ->
                    FilterChip(selected = f.kind == k, onClick = { onEdit { it.copy(kind = k) } }, label = { Text(k.label) })
                }
            }
            OutlinedTextField(
                value = f.name,
                onValueChange = { v -> onEdit { it.copy(name = v) } },
                label = { Text(nameLabel(f.kind)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.address,
                onValueChange = { v -> onEdit { it.copy(address = v) } },
                label = { Text("Address") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            PlacePicker(state)  { p -> onEdit { it.copy(place = p) } }

            Overline("Check-in")
            DateTimeRow(f.checkIn, f.checkInTime, Stay.DEFAULT_CHECK_IN, state.use24Hour, onDate = { picker = Picker.CHECK_IN_DATE }, onTime = { picker = Picker.CHECK_IN_TIME })
            Overline("Check-out")
            DateTimeRow(f.checkOut, f.checkOutTime, Stay.DEFAULT_CHECK_OUT, state.use24Hour, onDate = { picker = Picker.CHECK_OUT_DATE }, onTime = { picker = Picker.CHECK_OUT_TIME })
            Text(
                f.error ?: (if (f.nights == 1L) "1 night" else "${f.nights} nights"),
                style = MaterialTheme.typography.bodyMedium,
                color = if (f.error != null) WaypointTheme.colors.statusCancelled else WaypointTheme.colors.textSecondary,
            )

            OutlinedTextField(
                value = f.confirmation,
                onValueChange = { v -> onEdit { it.copy(confirmation = v) } },
                label = { Text("Confirmation code") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.phone,
                onValueChange = { v -> onEdit { it.copy(phone = v) } },
                label = { Text("Phone") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.link,
                onValueChange = { v -> onEdit { it.copy(link = v) } },
                label = { Text("Booking link") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.notes,
                onValueChange = { v -> onEdit { it.copy(notes = v) } },
                label = { Text("Notes (door code, Wi-Fi, host…)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = onSave, enabled = f.canSave, modifier = Modifier.fillMaxWidth()) { Text(if (state.isNew) "Add stay" else "Save") }
            Text(
                "Stored only on this phone, like everything else in Waypoint.",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }

    when (val p = picker) {
        Picker.CHECK_IN_DATE, Picker.CHECK_OUT_DATE -> {
            val initial = if (p == Picker.CHECK_IN_DATE) f.checkIn else f.checkOut
            val ds = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { picker = null },
                confirmButton = {
                    TextButton(onClick = {
                        ds.selectedDateMillis?.let { ms ->
                            val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            if (p == Picker.CHECK_IN_DATE) onCheckIn(d) else onEdit { it.copy(checkOut = d) }
                        }
                        picker = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picker = null }) { Text("Cancel") } },
            ) { DatePicker(ds) }
        }
        Picker.CHECK_IN_TIME, Picker.CHECK_OUT_TIME -> {
            val isIn = p == Picker.CHECK_IN_TIME
            val initial = (if (isIn) f.checkInTime else f.checkOutTime) ?: if (isIn) Stay.DEFAULT_CHECK_IN else Stay.DEFAULT_CHECK_OUT
            val tp = rememberTimePickerState(initial.hour, initial.minute, state.use24Hour)
            TimePickerDialog(
                onDismissRequest = { picker = null },
                title = { Text(if (isIn) "Check-in time" else "Check-out time") },
                confirmButton = {
                    TextButton(onClick = {
                        val t = LocalTime.of(tp.hour, tp.minute)
                        onEdit { if (isIn) it.copy(checkInTime = t) else it.copy(checkOutTime = t) }
                        picker = null
                    }) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        onEdit { if (isIn) it.copy(checkInTime = null) else it.copy(checkOutTime = null) }
                        picker = null
                    }) { Text("No time") }
                },
            ) { TimePicker(tp) }
        }
        null -> Unit
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete stay?") },
            text = { Text("“${f.name}” is removed from the trip.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = WaypointTheme.colors.statusCancelled) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun nameLabel(kind: StayKind) = when (kind) {
    StayKind.HOTEL -> "Hotel name"
    StayKind.RENTAL -> "Listing name"
    StayKind.HOSTEL -> "Hostel name"
    StayKind.FRIENDS -> "Whose place"
    StayKind.OTHER -> "Name"
}

@Composable
private fun DateTimeRow(date: LocalDate, time: LocalTime?, typical: LocalTime, use24Hour: Boolean, onDate: () -> Unit, onTime: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedButton(onClick = onDate, modifier = Modifier.weight(1.6f)) { Text(date.format(DATE), maxLines = 1) }
        OutlinedButton(onClick = onTime, modifier = Modifier.weight(1f)) {
            Text(
                time?.let { clock(it, use24Hour) } ?: "~${clock(typical, use24Hour)}",
                color = if (time == null) WaypointTheme.colors.textTertiary else androidx.compose.ui.graphics.Color.Unspecified,
                maxLines = 1,
            )
        }
    }
}

private fun clock(t: LocalTime, h24: Boolean) =
    t.format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", Locale.getDefault()))

@Composable
private fun PlacePicker(state: StayEditUiState, onPick: (dev.waypoint.core.domain.trips.StayPlace) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Overline("City (sets the time zone)")
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.form.place?.city ?: "Choose", modifier = Modifier.weight(1f))
                    Text(state.form.place?.zone?.id ?: "", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                state.places.forEach { p ->
                    DropdownMenuItem(text = { Text(p.city) }, onClick = { onPick(p); open = false })
                }
            }
        }
    }
}
