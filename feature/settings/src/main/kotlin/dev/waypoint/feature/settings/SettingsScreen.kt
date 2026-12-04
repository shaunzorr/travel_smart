package dev.waypoint.feature.settings

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.model.NotificationKind
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale

@Composable
internal fun SettingsRoute(onBack: () -> Unit, onOpenNotifications: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state, viewModel, onBack, onOpenNotifications)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(state: SettingsUiState, vm: SettingsViewModel, onBack: () -> Unit, onOpenNotifications: () -> Unit) {
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ApiKeySection(state, vm)
            ClaudeSection(state.settings.hasClaudeKey, vm::saveClaudeKey, vm::clearClaudeKey)
            BudgetSection(state, vm)
            HomeSection(state, vm)
            NotificationsEntry(state, onOpenNotifications)
            AlertsSection(state, vm)
            RemindersSection(state, vm)
            DataSourcesSection(state, vm)
            BackupSection()
            CreditsSection()
            SystemSection()
            Text(
                "Waypoint has no server and no account. Flights, bookings and keys stay on this phone. " +
                    "Network calls go straight from the phone: FlightAware (your key), and if enabled Open-Meteo weather, " +
                    "airline logos and NASA map tiles (airport/tile coordinates only).",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
                modifier = Modifier.padding(top = Spacing.lg),
            )
            VersionFooter()
        }
    }
}

@Composable
private fun ApiKeySection(state: SettingsUiState, vm: SettingsViewModel) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var key by rememberSaveable { mutableStateOf("") }
    SectionCard(title = "FlightAware AeroAPI") {
        Text(
            if (state.settings.hasApiKey) "Key saved (encrypted with Android Keystore)" else "No key — live tracking is off",
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.settings.hasApiKey) WaypointTheme.colors.statusOnTime else WaypointTheme.colors.statusMinorDelay,
        )
        Spacer(Modifier.height(Spacing.sm))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text(if (state.settings.hasApiKey) "Replace key" else "API key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Button(onClick = { vm.saveApiKey(key); key = ""; haptics.confirm() }, enabled = key.length >= 8) { Text("Save key") }
            if (state.settings.hasApiKey) OutlinedButton(onClick = { vm.clearApiKey(); haptics.reject() }) { Text("Remove") }
        }
        TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.flightaware.com/aeroapi/portal/")))
        }) { Text("Get a key (Personal tier)") }
    }
}

@Composable
private fun BudgetSection(state: SettingsUiState, vm: SettingsViewModel) {
    val b = state.budget
    var budgetText by rememberSaveable(state.settings.monthlyBudgetUsd) { mutableStateOf(String.format(Locale.US, "%.2f", state.settings.monthlyBudgetUsd)) }
    SectionCard(title = "API spend this month") {
        val tint = when (b.level) {
            BudgetLevel.NORMAL -> WaypointTheme.colors.statusOnTime
            BudgetLevel.CONSERVE -> WaypointTheme.colors.statusMinorDelay
            BudgetLevel.EXHAUSTED -> WaypointTheme.colors.statusCancelled
        }
        Text(String.format(Locale.US, "US$%.3f of $%.2f", b.spentUsd, b.budgetUsd), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(Spacing.sm))
        LinearProgressIndicator(progress = { b.fraction.toFloat().coerceIn(0f, 1f) }, color = tint, trackColor = WaypointTheme.colors.outline, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "${state.callsThisMonth} calls · " + when (b.level) {
                BudgetLevel.NORMAL -> "normal polling"
                BudgetLevel.CONSERVE -> "≥ 80 %: intervals doubled"
                BudgetLevel.EXHAUSTED -> "budget reached: only post-landing catch-ups"
            },
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(Spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OutlinedTextField(
                value = budgetText,
                onValueChange = { budgetText = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                label = { Text("Monthly budget (USD)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { budgetText.toDoubleOrNull()?.let(vm::setBudget) }) { Text("Set") }
        }
        Text(
            "Estimates use the per-query fees in AeroApiCosts.kt. The Personal tier includes US$5/month free.",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textTertiary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSection(state: SettingsUiState, vm: SettingsViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var pickPassport by rememberSaveable { mutableStateOf(false) }
    SectionCard(title = "Home & documents") {
        Text(
            state.homeAirport?.let { "${it.code} · ${it.city ?: it.name} · ${it.timeZone.id}" } ?: "Home airport not set (times shown in device zone)",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; vm.searchAirports(it) },
            label = { Text("Set home airport") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        state.airportResults.take(5).forEach { a ->
            DropdownMenuItem(text = { Text("${a.code} · ${a.city ?: a.name}") }, onClick = { vm.setHomeAirport(a); query = "" })
        }
        Spacer(Modifier.height(Spacing.md))
        Overline("Passport expiry (date only)")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.profile.passportExpiry?.toString() ?: "Not set", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { pickPassport = true }) { Text("Change") }
            if (state.profile.passportExpiry != null) TextButton(onClick = { vm.setPassportExpiry(null) }) { Text("Clear") }
        }
    }
    if (pickPassport) {
        val ps = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { pickPassport = false },
            confirmButton = {
                TextButton(onClick = {
                    ps.selectedDateMillis?.let { vm.setPassportExpiry(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    pickPassport = false
                }) { Text("OK") }
            },
        ) { DatePicker(ps) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertsSection(state: SettingsUiState, vm: SettingsViewModel) {
    val s = state.settings
    var threshold by remember(s.delayThresholdMinutes) { mutableIntStateOf(s.delayThresholdMinutes) }
    var turnaround by remember(s.turnaroundMinutes) { mutableIntStateOf(s.turnaroundMinutes) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    SectionCard(title = "Alerts") {
        Text("Delay alerts from ${threshold} min change", style = MaterialTheme.typography.bodyMedium)
        Slider(value = threshold.toFloat(), onValueChange = { threshold = it.toInt() }, onValueChangeFinished = { vm.setDelayThreshold(threshold) }, valueRange = 5f..60f, steps = 10)
        Text("Inbound aircraft turnaround ${turnaround} min", style = MaterialTheme.typography.bodyMedium)
        Slider(value = turnaround.toFloat(), onValueChange = { turnaround = it.toInt() }, onValueChangeFinished = { vm.setTurnaround(turnaround) }, valueRange = 20f..120f, steps = 19)
        SwitchRow("24-hour clock", s.use24HourClock, vm::setUse24Hour)
        SwitchRow("Quiet hours", s.quietHours.enabled) { vm.setQuietHours(s.quietHours.copy(enabled = it)) }
        if (s.quietHours.enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = { editing = "start" }) { Text("From ${s.quietHours.start}") }
                TextButton(onClick = { editing = "end" }) { Text("Until ${s.quietHours.end}") }
            }
            Text(
                "Silent during these hours, except cancellations and gate changes within 4 h of departure.",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
        }
    }
    editing?.let { which ->
        val initial = if (which == "start") s.quietHours.start else s.quietHours.end
        val tp = rememberTimePickerState(initial.hour, initial.minute, s.use24HourClock)
        TimePickerDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (which == "start") "Quiet from" else "Quiet until") },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(tp.hour, tp.minute)
                    vm.setQuietHours(if (which == "start") s.quietHours.copy(start = t) else s.quietHours.copy(end = t))
                    editing = null
                }) { Text("OK") }
            },
        ) { TimePicker(tp) }
    }
}

@Composable
private fun RemindersSection(state: SettingsUiState, vm: SettingsViewModel) {
    val r = state.settings.reminders
    var buffer by remember(r.airportBufferMinutes) { mutableIntStateOf(r.airportBufferMinutes) }
    var drive by remember(r.driveMinutes) { mutableIntStateOf(r.driveMinutes) }
    var checkIn by remember(r.checkInHoursDefault) { mutableIntStateOf(r.checkInHoursDefault) }
    val n = state.settings.notifications
    SectionCard(title = "Reminder timing") {
        if (n.isOn(NotificationKind.CHECK_IN_OPENS)) {
            Text("Default ${checkIn} h before departure (EK, SQ, CX, QR use 48 h)", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
            Slider(value = checkIn.toFloat(), onValueChange = { checkIn = it.toInt() }, onValueChangeFinished = { vm.setReminders(r.copy(checkInHoursDefault = checkIn)) }, valueRange = 12f..72f, steps = 4)
        }
        if (n.isOn(NotificationKind.LEAVE_FOR_AIRPORT)) {
            Text("Be at the airport ${buffer} min before · ${drive} min drive", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
            Slider(value = buffer.toFloat(), onValueChange = { buffer = it.toInt() }, onValueChangeFinished = { vm.setReminders(r.copy(airportBufferMinutes = buffer)) }, valueRange = 30f..240f, steps = 13)
            Slider(value = drive.toFloat(), onValueChange = { drive = it.toInt() }, onValueChangeFinished = { vm.setReminders(r.copy(driveMinutes = drive)) }, valueRange = 0f..180f, steps = 35)
            Text("Recalculates when your flight is delayed. Override per flight in its booking.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
        if (!n.isOn(NotificationKind.CHECK_IN_OPENS) && !n.isOn(NotificationKind.LEAVE_FOR_AIRPORT)) {
            Text("Check-in and leave-for-airport reminders are off (Notifications).", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
}

@Composable
private fun NotificationsEntry(state: SettingsUiState, onOpen: () -> Unit) {
    val n = state.settings.notifications
    SectionCard(title = "Notifications", onClick = onOpen) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${n.enabledCount} of ${NotificationKind.entries.size} types on", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Delays, gates, reminders, stays, live countdown. Turn any of them off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textSecondary,
                )
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = WaypointTheme.colors.textTertiary)
        }
    }
}

@Composable
private fun DataSourcesSection(state: SettingsUiState, vm: SettingsViewModel) {
    SectionCard(title = "Extras (optional network)") {
        SwitchRow("Weather at airports", state.settings.showWeather, vm::setShowWeather)
        Text("Open-Meteo, free, no account. Sends only the airport's coordinates.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        SwitchRow("Airline logos", state.settings.showAirlineLogos, vm::setShowLogos)
        Text("Downloaded from Google's public logo CDN (reveals which airlines you view). Off = offline monograms.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
    }
}

@Composable
private fun CreditsSection() {
    SectionCard(title = "Data & credits") {
        listOf(
            "Flight data: FlightAware AeroAPI (your key)",
            "Weather: Open-Meteo.com, CC BY 4.0",
            "Airlines: OpenFlights.org, Open Database License (ODbL)",
            "Airports: OurAirports, public domain",
            "Map outlines: Natural Earth, public domain",
            "Satellite imagery: NASA Blue Marble via NASA GIBS",
            "Time zones: timezone-boundary-builder (ODbL) via timezonefinder",
        ).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary) }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Surfaces the OS switches that silently break background tracking. */
@Composable
private fun SystemSection() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val notificationsOk = remember(tick) { notificationsGranted(context) }
    val exactOk = remember(tick) { exactAlarmsAllowed(context) }
    val batteryOk = remember(tick) { ignoringBatteryOptimizations(context) }

    SectionCard(title = "Background tracking") {
        StatusLine("Notifications", notificationsOk, "Allow") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        StatusLine("Exact alarms (live window start)", exactOk, "Allow") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
        }
        StatusLine("Unrestricted battery", batteryOk, "Open") {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        Text(
            "Battery optimisation is optional; some OEMs (Samsung, Xiaomi) kill background work without it.",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textTertiary,
        )
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean, action: String, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(if (ok) "OK" else "Off", style = MaterialTheme.typography.bodySmall, color = if (ok) WaypointTheme.colors.statusOnTime else WaypointTheme.colors.statusMinorDelay)
        }
        if (!ok) TextButton(onClick = onFix) { Text(action) }
    }
}

private fun notificationsGranted(c: Context) =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun exactAlarmsAllowed(c: Context) =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun ignoringBatteryOptimizations(c: Context) =
    c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
