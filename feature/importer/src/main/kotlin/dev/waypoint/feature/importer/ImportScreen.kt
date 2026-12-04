package dev.waypoint.feature.importer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.data.importer.DraftFlight
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.Stay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ImportRoute(onBack: () -> Unit, onDone: (Long) -> Unit, onOpenSettings: () -> Unit, vm: ImportViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        val s = state
        if (s is ImportUiState.Done && s.outcome.problems.isEmpty()) onDone(s.outcome.tripId)
    }
    ImportScreen(state, onBack, onRetry = vm::read, onOpenSettings = onOpenSettings, onEdit = vm::edit, onSave = vm::save, onOpenTrip = onDone)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportScreen(
    state: ImportUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onEdit: ((Review) -> Review) -> Unit,
    onSave: () -> Unit,
    onOpenTrip: (Long) -> Unit,
) {
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Import booking") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
        bottomBar = {
            val s = state
            if (s is ImportUiState.Reviewing) {
                Button(
                    onClick = onSave,
                    enabled = s.review.canSave && !s.saving,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.screenGutter),
                ) { Text(if (s.saving) "Saving…" else "Add ${s.review.count} to ${if (s.review.tripId == null) "new trip" else "trip"}") }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (state) {
                ImportUiState.Reading -> Centered {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(Spacing.lg))
                    Text("Claude is reading your confirmation…", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Usually 10–30 seconds. What you shared goes to Anthropic with your API key, nowhere else.",
                        style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary, textAlign = TextAlign.Center,
                    )
                }
                is ImportUiState.Failed -> Centered {
                    Text(state.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Spacing.lg))
                    if (state.needsKey) Button(onClick = onOpenSettings) { Text("Open Settings") } else Button(onClick = onRetry) { Text("Try again") }
                    if (state.needsKey) TextButtonRow("Try again", onRetry)
                }
                is ImportUiState.Reviewing -> ReviewList(state.review, onEdit)
                is ImportUiState.Done -> Centered {
                    Text("Added ${state.outcome.added}" + if (state.outcome.merged > 0) ", updated ${state.outcome.merged}" else "", style = MaterialTheme.typography.titleMedium)
                    state.outcome.problems.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.statusMinorDelay, textAlign = TextAlign.Center) }
                    Spacer(Modifier.height(Spacing.lg))
                    Button(onClick = { onOpenTrip(state.outcome.tripId) }) { Text("Open trip") }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(Spacing.xl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }
}

@Composable
private fun TextButtonRow(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(label) }
}

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private fun at(i: Instant?, z: ZoneId) = i?.atZone(z)?.format(CLOCK)

@Composable
private fun ReviewList(r: Review, onEdit: ((Review) -> Review) -> Unit) {
    val d = r.draft
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.screenGutter),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item("summary") {
            SectionCard {
                val found = d.flights.size + d.stays.size + d.plans.size
                Text(if (found == 0) "Found a document" else "Found $found booking" + if (found == 1) "" else "s", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Read by Claude Opus 5.5 · about ${cents(d.costUsd)}. Check the details: anything wrong can be edited after saving.",
                    style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary,
                )
                d.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.statusMinorDelay, modifier = Modifier.padding(top = Spacing.sm)) }
                d.skipped.forEach { Text("Left out: $it", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.statusCancelled) }
            }
        }
        item("target") { TargetCard(r, onEdit) }
        if (d.flights.isNotEmpty()) item("flights") {
            SectionCard(title = "Flights") {
                d.flights.forEachIndexed { i, f ->
                    if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
                    CheckRow(i in r.flights, { on -> onEdit { it.copy(flights = toggle(it.flights, i, on)) } }, "${f.label}  ${f.origin.code} → ${f.destination.code}", flightLine(f))
                }
            }
        }
        if (d.stays.isNotEmpty()) item("stays") {
            SectionCard(title = "Stays") {
                d.stays.forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
                    CheckRow(i in r.stays, { on -> onEdit { it.copy(stays = toggle(it.stays, i, on)) } }, s.name, stayLine(s))
                }
            }
        }
        if (d.plans.isNotEmpty()) item("plans") {
            SectionCard(title = "Other bookings") {
                d.plans.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
                    CheckRow(i in r.plans, { on -> onEdit { it.copy(plans = toggle(it.plans, i, on)) } }, "${p.kind.label}: ${p.title}", planLine(p))
                }
            }
        }
        if (d.files.isNotEmpty() || d.document != null) item("doc") {
            SectionCard(title = "Document") {
                val what = d.document?.let { "${it.kind.label}: ${it.title}" } ?: "Confirmation"
                val files = d.files.joinToString { it.displayName }.ifEmpty { "details only, no file" }
                CheckRow(r.keepDocument, { on -> onEdit { it.copy(keepDocument = on) } }, what, listOfNotNull(d.document?.reference, files).joinToString(" · "))
            }
        }
        item("space") { Spacer(Modifier.height(Spacing.xl)) }
    }
}

@Composable
private fun TargetCard(r: Review, onEdit: ((Review) -> Review) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SectionCard(title = "Add to") {
        Row(Modifier.fillMaxWidth().clickable { onEdit { it.copy(tripId = null) } }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = r.tripId == null, onClick = { onEdit { it.copy(tripId = null) } })
            Text("New trip", style = MaterialTheme.typography.bodyLarge)
        }
        if (r.tripId == null) {
            OutlinedTextField(r.newTripName, { v -> onEdit { it.copy(newTripName = v) } }, label = { Text("Trip name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        if (r.trips.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = r.tripId != null, onClick = { if (r.tripId == null) open = true })
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(r.trips.firstOrNull { it.id == r.tripId }?.name ?: "An existing trip", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        r.trips.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.name + if (t.id == r.draft.suggestedTripId) "  (same dates)" else "") },
                                onClick = { onEdit { it.copy(tripId = t.id) }; open = false },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
        }
    }
}

private fun toggle(set: Set<Int>, i: Int, on: Boolean) = if (on) set + i else set - i

private fun flightLine(f: DraftFlight): String = listOfNotNull(
    f.date.format(DAY),
    at(f.departure, f.origin.timeZone)?.let { dep -> dep + (at(f.arrival, f.destination.timeZone)?.let { " → $it" } ?: "") } ?: "times from FlightAware",
    f.booking?.bookingReference?.let { "Ref $it" },
    f.booking?.seat?.let { "Seat $it" },
).joinToString(" · ")

private fun stayLine(s: Stay): String = listOfNotNull(
    "${s.checkIn.format(DAY)} → ${s.checkOut.format(DAY)} · ${s.nights} night" + if (s.nights == 1) "" else "s",
    s.checkInTime?.let { "in ${it.format(CLOCK)}" },
    s.confirmation?.let { "Conf. $it" },
    s.address,
).joinToString(" · ")

private fun planLine(p: Plan): String = listOfNotNull(
    p.startDate.format(DAY) + (p.startTime?.let { " ${it.format(CLOCK)}" } ?: ""),
    listOfNotNull(p.location, p.endLocation).joinToString(" → ").ifEmpty { null },
    p.confirmation?.let { "Conf. $it" },
).joinToString(" · ")

private fun cents(usd: Double): String = if (usd < 0.01) "under 1¢" else String.format(Locale.US, "%.0f¢", usd * 100)

