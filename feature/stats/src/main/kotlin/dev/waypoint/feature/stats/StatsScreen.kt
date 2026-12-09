package dev.waypoint.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.EmptyState
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.stats.FlightStats
import dev.waypoint.core.domain.stats.Ranked
import dev.waypoint.core.domain.stats.StatFlight
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.ui.label
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun StatsRoute(onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onOpenLogbook: () -> Unit, onOpenRecap: (Int) -> Unit, vm: StatsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    StatsScreen(state, vm, onBack, onOpenFlight, onOpenLogbook, onOpenRecap)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsScreen(state: StatsUiState, vm: StatsViewModel, onBack: () -> Unit, onOpenFlight: (Long) -> Unit, onOpenLogbook: () -> Unit, onOpenRecap: (Int) -> Unit) {
    var pickingRange by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Stats") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = { vm.toggleUnits() }) { Text(if (state.useMiles) "mi" else "km") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                RangePreset.entries.forEach { p ->
                    FilterChip(
                        selected = state.preset == p,
                        onClick = { if (p == RangePreset.CUSTOM) pickingRange = true else vm.select(p) },
                        label = { Text(if (p == RangePreset.CUSTOM && state.preset == p) customLabel(state) else p.label) },
                    )
                }
            }
            val s = state.stats
            if (s == null || s.flights == 0) {
                if (!state.loading) EmptyState(
                    Icons.Rounded.Insights,
                    "No completed flights in this range",
                    "Stats build from flights you've taken. Log past flights to fill in your history.",
                    action = { TextButton(onClick = onOpenLogbook) { Text("Open history") } },
                )
            } else {
                val recapYear = if (state.preset == RangePreset.LAST_YEAR) java.time.LocalDate.now().year - 1 else java.time.LocalDate.now().year
                androidx.compose.material3.FilledTonalButton(onClick = { onOpenRecap(recapYear) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Your $recapYear recap ✨")
                }
                state.map?.let { RouteMapCard(it) }
                StatsBody(s, state.useMiles, onOpenFlight)
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
    if (pickingRange) {
        val rs = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { pickingRange = false },
            confirmButton = {
                TextButton(onClick = {
                    fun d(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    vm.setCustom(d(rs.selectedStartDateMillis), d(rs.selectedEndDateMillis))
                    pickingRange = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { pickingRange = false }) { Text("Cancel") } },
        ) { DateRangePicker(rs, modifier = Modifier.height(480.dp)) }
    }
}

private fun customLabel(state: StatsUiState): String {
    val f = DateTimeFormatter.ofPattern("d MMM yy")
    return "${state.custom.start?.format(f) ?: "…"} – ${state.custom.end?.format(f) ?: "…"}"
}

private fun fmt(d: Double, decimals: Int = 0) = String.format(Locale.US, "%,.${decimals}f", d)

private fun distance(km: Double, miles: Boolean) = if (miles) "${fmt(GeoMath.kmToMiles(km))} mi" else "${fmt(km)} km"

private fun hours(d: Duration): String {
    val h = d.toHours()
    return if (h >= 100) "${fmt(h.toDouble())} h" else Countdown.formatDuration(d)
}

@Composable
private fun StatsBody(s: FlightStats, miles: Boolean, onOpenFlight: (Long) -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Hero("Flights", fmt(s.flights.toDouble()))
            Hero("Distance", distance(s.distanceKm, miles))
            Hero("In the air", hours(s.airborne))
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            "${fmt(s.timesAroundEarth, 2)}× around the Earth · ${fmt(s.percentToMoon, 1)} % of the way to the Moon",
            style = MaterialTheme.typography.bodyMedium,
            color = WaypointTheme.colors.accent,
        )
        if (s.estimatedDurations > 0) {
            Text("${s.estimatedDurations} flight time(s) estimated from distance", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
    SectionCard(title = "Collection") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InfoTile("Airports", "${s.airports}")
            InfoTile("Countries", "${s.countries}")
            InfoTile("Airlines", "${s.airlines}")
        }
        Spacer(Modifier.height(Spacing.md))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InfoTile("Aircraft types", "${s.aircraftTypes}")
            InfoTile("Tails", "${s.uniqueRegistrations}")
            InfoTile("Same tail again", "${s.repeatRegistrations.size}")
        }
    }
    if (s.flightsPerYear.size > 1) {
        SectionCard(title = "Flights per year") { YearBars(s.flightsPerYear) }
    }
    TopList("Top routes", s.topRoutes)
    TopList("Top airports", s.topAirports)
    TopList("Top airlines", s.topAirlines)
    TopList("Top aircraft", s.topAircraft)
    if (s.repeatRegistrations.isNotEmpty()) TopList("Planes you've flown more than once", s.repeatRegistrations.take(5))
    SectionCard(title = "Records") {
        Record("Longest", s.longestByDistance, miles, onOpenFlight)
        Record("Shortest", s.shortestByDistance, miles, onOpenFlight)
        Record("Longest in the air", s.longestByDuration, miles, onOpenFlight)
        Record("Quickest hop", s.shortestByDuration, miles, onOpenFlight)
    }
    SectionCard(title = "Delays") {
        val d = s.delays
        if (d.flightsWithData == 0) {
            Text("Needs actual arrival times — these come from tracked flights or history lookups.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoTile("On time", "${fmt(d.onTimePercent)} %", valueColor = WaypointTheme.colors.statusOnTime)
                InfoTile("Average", "${fmt(d.averageMinutes)} min")
                InfoTile("Total", Countdown.formatDuration(Duration.ofMinutes(d.totalMinutes)))
            }
            d.worst?.let {
                Spacer(Modifier.height(Spacing.sm))
                Text("Worst: ${it.label} ${it.route} on ${it.date}, ${it.arrivalDelayMinutes} min late", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.statusMinorDelay, modifier = Modifier.clickable { onOpenFlight(it.flightId) })
            }
            if (d.averageByAirline.size > 1) {
                Spacer(Modifier.height(Spacing.sm))
                Overline("Average delay by airline")
                d.averageByAirline.take(5).forEach { (a, m) -> KeyValue(a, "${fmt(m)} min") }
            }
            Text("On time = arrived ≤ 15 min after schedule. Based on ${d.flightsWithData} flight(s) with actual times.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
    SectionCard(title = "Seat habits") {
        val seats = s.seats
        if (seats.byType.isEmpty() && seats.byCabin.isEmpty()) {
            Text("Add seats to your bookings to see these.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(SeatType.WINDOW, SeatType.MIDDLE, SeatType.AISLE).forEach { InfoTile(it.label(), "${seats.byType[it] ?: 0}") }
            }
            Spacer(Modifier.height(Spacing.sm))
            CabinClass.entries.filter { (seats.byCabin[it] ?: 0) > 0 }.forEach { KeyValue(it.label(), "${seats.byCabin[it]}") }
            seats.favouriteRow?.let { KeyValue("Favourite row", "$it") }
        }
    }
    SectionCard(title = "Body clock") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            InfoTile("Time zones crossed", "${s.timeZonesCrossed}")
            InfoTile("Night flights", "${s.nightFlights}")
            InfoTile("Red-eyes", "${s.redEyes}")
        }
        s.busiestMonth?.let {
            Spacer(Modifier.height(Spacing.sm))
            KeyValue("Busiest month", "${it.key.format(DateTimeFormatter.ofPattern("MMMM yyyy"))} · ${it.count} flights")
        }
    }
}

@Composable
private fun Hero(label: String, value: String) {
    Column {
        Overline(label)
        Text(value, style = WaypointTextStyles.time)
    }
}

@Composable
private fun <T> TopList(title: String, items: List<Ranked<T>>) {
    if (items.isEmpty()) return
    SectionCard(title = title) {
        val max = items.maxOf { it.count }.toFloat()
        items.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(r.key.toString(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(110.dp))
                val accent = WaypointTheme.colors.accent
                Canvas(Modifier.weight(1f).height(8.dp)) {
                    drawRoundRect(accent.copy(alpha = 0.85f), size = Size(size.width * (r.count / max), size.height), cornerRadius = CornerRadius(8f))
                }
                Text("${r.count}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = Spacing.sm).width(28.dp))
            }
        }
    }
}

@Composable
private fun Record(label: String, f: StatFlight?, miles: Boolean, onOpenFlight: (Long) -> Unit) {
    if (f == null) return
    val detail = listOfNotNull(f.distanceKm?.let { distance(it, miles) }, f.duration?.let { Countdown.formatDuration(it) + if (f.durationEstimated) " est." else "" }).joinToString(" · ")
    Row(Modifier.fillMaxWidth().clickable { onOpenFlight(f.flightId) }.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Overline(label)
            Text("${f.route} · ${f.label}", style = MaterialTheme.typography.bodyLarge)
        }
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary)
    }
}

@Composable
private fun KeyValue(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary)
    }
}

@Composable
private fun YearBars(perYear: Map<Int, Int>) {
    val years = (perYear.keys.min()..perYear.keys.max()).toList()
    val max = perYear.values.max().toFloat()
    val accent = WaypointTheme.colors.accent
    val track = WaypointTheme.colors.outline
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val gap = 6.dp.toPx()
        val w = (size.width - gap * (years.size - 1)) / years.size
        years.forEachIndexed { i, y ->
            val h = size.height * ((perYear[y] ?: 0) / max)
            val x = i * (w + gap)
            drawRoundRect(track, topLeft = Offset(x, 0f), size = Size(w, size.height), cornerRadius = CornerRadius(6f))
            drawRoundRect(accent, topLeft = Offset(x, size.height - h), size = Size(w, h), cornerRadius = CornerRadius(6f))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(years.first(), years.last()).distinct().forEach { Text("$it", style = MaterialTheme.typography.labelSmall, color = WaypointTheme.colors.textTertiary) }
    }
}
