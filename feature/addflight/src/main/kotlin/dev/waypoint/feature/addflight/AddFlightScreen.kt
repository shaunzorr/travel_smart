package dev.waypoint.feature.addflight

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.RouteHeader
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.FlightCandidate
import dev.waypoint.core.ui.BookingForm
import dev.waypoint.core.ui.TimeDisplay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
internal fun AddFlightRoute(onDone: (Long, String?) -> Unit, onBack: () -> Unit, onOpenSettings: () -> Unit, onScan: () -> Unit, viewModel: AddFlightViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    LaunchedEffect(state.savedFlightId) { state.savedFlightId?.let { haptics.confirm(); onDone(it, state.savedNotice) } }
    BackHandler { if (!viewModel.back()) onBack() }
    AddFlightScreen(state, viewModel, onBack = { if (!viewModel.back()) onBack() }, onOpenSettings = onOpenSettings, onScan = onScan)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFlightScreen(state: AddFlightUiState, vm: AddFlightViewModel, onBack: () -> Unit, onOpenSettings: () -> Unit, onScan: () -> Unit) {
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (state.step) {
                            AddStep.SEARCH -> "Add flight"
                            AddStep.RESULTS -> "Pick your leg"
                            AddStep.DETAILS -> "Your booking"
                            AddStep.MANUAL -> "Enter manually"
                        },
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        val times = TimeDisplay(state.use24Hour, java.time.ZoneId.systemDefault())
        AnimatedContent(state.step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "step", modifier = Modifier.padding(padding)) { step ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(Spacing.screenGutter),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                when (step) {
                    AddStep.SEARCH -> SearchStep(state, vm, onOpenSettings, onScan)
                    AddStep.RESULTS -> {
                        vm.legChain()?.let { chain ->
                            SectionCard(accent = WaypointTheme.colors.accent) {
                                Text("Multi-stop flight", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    chain.joinToString(" → ") { it.origin.code } + " → " + chain.last().destination.code,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = WaypointTheme.colors.textSecondary,
                                )
                                androidx.compose.material3.Button(onClick = vm::addAllLegs, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
                                    Text("Add all ${chain.size} legs as one trip")
                                }
                                Text("Or pick just your leg below.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                            }
                        }
                        state.candidates.forEach { c -> CandidateCard(c, times) { vm.select(c) } }
                    }
                    AddStep.DETAILS -> DetailsStep(state, vm, times)
                    AddStep.MANUAL -> ManualStep(state, vm)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchStep(state: AddFlightUiState, vm: AddFlightViewModel, onOpenSettings: () -> Unit, onScan: () -> Unit) {
    OutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
        Spacer(Modifier.padding(start = Spacing.sm))
        Text("Scan boarding pass or screenshot")
    }
    OutlinedTextField(
        value = state.flightNumber,
        onValueChange = vm::onFlightNumber,
        label = { Text("Flight number") },
        placeholder = { Text("QF71") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { vm.search() }),
        modifier = Modifier.fillMaxWidth(),
    )
    DateButton(state.date, vm::onDate)
    val history = vm.needsHistoryLookup()
    if (state.isPast) {
        SectionCard(accent = WaypointTheme.colors.accent) {
            Text("Past flight", style = MaterialTheme.typography.titleSmall)
            Text(
                "Logged for your stats only — never tracked or polled." +
                    if (history) " FlightAware's live data only goes back 10 days, so a lookup uses the pricier history endpoint. Manual entry is free." else "",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textSecondary,
            )
        }
    }
    Button(onClick = vm::search, enabled = !state.searching, modifier = Modifier.fillMaxWidth()) {
        if (state.searching) CircularProgressIndicator(Modifier.height(18.dp()), strokeWidth = 2.dp())
        else Text(if (history) "Look up in FlightAware history" else "Find flight")
    }
    Text(
        if (history) "History lookup ≈ US$${"%.3f".format(java.util.Locale.US, state.historyLookupCostUsd.takeIf { it > 0 } ?: 0.025)} per query."
        else "Each lookup is one paid AeroAPI query (about half a US cent).",
        style = MaterialTheme.typography.bodySmall,
        color = WaypointTheme.colors.textTertiary,
    )
    if (state.confirmHistoryLookup) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = vm::dismissHistoryLookup,
            title = { Text("Paid history lookup") },
            text = { Text("This uses FlightAware's history endpoint, about US$${"%.3f".format(java.util.Locale.US, state.historyLookupCostUsd)} for this query, and counts towards your monthly budget. Manual entry is free.") },
            confirmButton = { TextButton(onClick = vm::confirmHistoryLookup) { Text("Look it up") } },
            dismissButton = { TextButton(onClick = { vm.dismissHistoryLookup(); vm.startManual() }) { Text("Enter manually") } },
        )
    }
    state.error?.let { Text(it, color = WaypointTheme.colors.statusCancelled, style = MaterialTheme.typography.bodyMedium) }
    if (state.needsApiKey) TextButton(onClick = onOpenSettings) { Text("Open settings") }
    if (state.offerManual || state.error == null) {
        TextButton(onClick = vm::startManual) { Text(if (state.isPast) "Enter it manually (free)" else "Enter flight details manually") }
    }
}

/** Departure date (origin-local). Past dates switch the flow into logbook mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(date: LocalDate, onDate: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
        Spacer(Modifier.padding(start = Spacing.sm))
        Text("Departs " + date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy")) + " (local)")
    }
    if (picking) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(pickerState) }
    }
}

@Composable
private fun CandidateCard(c: FlightCandidate, times: TimeDisplay, onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        val dep = c.live.departure.scheduled
        val arr = c.live.arrival.scheduled
        Text(c.ident.display + (c.operatingIdent?.let { " · operated by $it" } ?: ""), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Spacing.md))
        RouteHeader(
            c.origin.code, c.origin.displayCity, c.destination.code, c.destination.displayCity,
            if (dep != null && arr != null) Countdown.formatDuration(Duration.between(dep, arr)) else null,
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(dep?.let { times.localWithDay(it, c.origin.timeZone) } ?: "—", style = MaterialTheme.typography.bodyMedium)
            Text(arr?.let { times.localWithDay(it, c.destination.timeZone) } ?: "—", style = MaterialTheme.typography.bodyMedium)
        }
        val meta = listOfNotNull(c.live.aircraftType, if (c.scheduleOnly) "timetable data" else null).joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
    }
}

@Composable
private fun DetailsStep(state: AddFlightUiState, vm: AddFlightViewModel, times: TimeDisplay) {
    state.selected?.let { CandidateCard(it, times) {} }
    Overline("Optional — all stays on this phone")
    BookingForm(state.booking, vm::onBooking)
    Button(onClick = vm::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) { Text("Save flight") }
}

private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())

@Suppress("unused")
private fun LocalDate.label() = format(DateTimeFormatter.ISO_LOCAL_DATE)
