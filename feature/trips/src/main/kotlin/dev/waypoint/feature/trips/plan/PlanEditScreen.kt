package dev.waypoint.feature.trips.plan

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import dev.waypoint.core.model.PlanKind
import dev.waypoint.feature.trips.components.DatePickDialog
import dev.waypoint.feature.trips.components.DateTimeRow
import dev.waypoint.feature.trips.components.PlacePicker
import dev.waypoint.feature.trips.components.TimePickDialog
import java.time.LocalTime

@Composable
internal fun PlanEditRoute(onDone: () -> Unit, vm: PlanEditViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    PlanEditScreen(state, onDone, vm::edit, vm::save, vm::delete)
}

private enum class PlanPicker { START_DATE, START_TIME, END_DATE, END_TIME }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PlanEditScreen(state: PlanEditUiState, onBack: () -> Unit, onEdit: ((PlanForm) -> PlanForm) -> Unit, onSave: () -> Unit, onDelete: () -> Unit) {
    val f = state.form
    var picker by rememberSaveable { mutableStateOf<PlanPicker?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "Add plan" else "Edit plan") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { if (!state.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete plan") } },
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
                PlanKind.entries.forEach { k -> FilterChip(selected = f.kind == k, onClick = { onEdit { it.copy(kind = k) } }, label = { Text(k.label) }) }
            }
            Field(f.title, { v -> onEdit { it.copy(title = v) } }, titleHint(f.kind), caps = KeyboardCapitalization.Sentences)
            PlacePicker(f.place, state.places) { p -> onEdit { it.copy(place = p) } }

            Overline(if (f.kind.isTransport) "Departs / pick-up" else "Starts")
            DateTimeRow(f.startDate, f.startTime, null, state.use24Hour, onDate = { picker = PlanPicker.START_DATE }, onTime = { picker = PlanPicker.START_TIME })
            Field(f.location, { v -> onEdit { it.copy(location = v) } }, if (f.kind.isTransport) "From (station, address, desk)" else "Where (venue, meeting point)")

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (f.kind.isTransport) "Arrival / drop-off" else "Has an end time", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = f.endDate != null, onCheckedChange = { on -> onEdit { it.copy(endDate = if (on) it.startDate else null, endTime = null) } })
            }
            if (f.endDate != null) {
                DateTimeRow(f.endDate, f.endTime, null, state.use24Hour, onDate = { picker = PlanPicker.END_DATE }, onTime = { picker = PlanPicker.END_TIME })
                if (f.kind.isTransport) Field(f.endLocation, { v -> onEdit { it.copy(endLocation = v) } }, "To (station, address, return desk)")
            }
            f.error?.let { Text(it, color = WaypointTheme.colors.statusCancelled, style = MaterialTheme.typography.bodyMedium) }

            Field(f.confirmation, { v -> onEdit { it.copy(confirmation = v) } }, "Confirmation / booking code", caps = KeyboardCapitalization.Characters)
            Field(f.phone, { v -> onEdit { it.copy(phone = v) } }, "Phone", type = KeyboardType.Phone)
            Field(f.link, { v -> onEdit { it.copy(link = v) } }, "Booking link", type = KeyboardType.Uri)
            OutlinedTextField(f.notes, { v -> onEdit { it.copy(notes = v) } }, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Button(onClick = onSave, enabled = f.canSave, modifier = Modifier.fillMaxWidth()) { Text(if (state.isNew) "Add plan" else "Save") }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
    when (picker) {
        PlanPicker.START_DATE -> DatePickDialog(f.startDate, { picker = null }, { d ->
            onEdit { it.copy(startDate = d, endDate = it.endDate?.let { e -> if (e.isBefore(d)) d else e }) }
        })
        PlanPicker.START_TIME -> TimePickDialog("Start time", f.startTime ?: LocalTime.of(9, 0), state.use24Hour, { picker = null }) { t -> onEdit { it.copy(startTime = t) } }
        PlanPicker.END_DATE -> DatePickDialog(f.endDate, { picker = null }, { d -> onEdit { it.copy(endDate = d) } })
        PlanPicker.END_TIME -> TimePickDialog("End time", f.endTime ?: LocalTime.of(17, 0), state.use24Hour, { picker = null }) { t -> onEdit { it.copy(endTime = t) } }
        null -> Unit
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete plan?") },
            text = { Text("“${f.title}” and any documents attached to it are removed.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = WaypointTheme.colors.statusCancelled) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun titleHint(kind: PlanKind) = when (kind) {
    PlanKind.CAR_RENTAL -> "Company (e.g. Hertz, compact SUV)"
    PlanKind.TRAIN -> "Train (e.g. Shinkansen Nozomi 21)"
    PlanKind.BUS -> "Bus / coach"
    PlanKind.FERRY -> "Ferry / cruise"
    PlanKind.TRANSFER -> "Transfer (e.g. hotel shuttle)"
    PlanKind.ACTIVITY -> "Tour or activity"
    PlanKind.RESTAURANT -> "Restaurant"
    PlanKind.EVENT -> "Event or show"
    PlanKind.OTHER -> "Title"
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, caps: KeyboardCapitalization = KeyboardCapitalization.None, type: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = type), modifier = Modifier.fillMaxWidth(),
    )
}
