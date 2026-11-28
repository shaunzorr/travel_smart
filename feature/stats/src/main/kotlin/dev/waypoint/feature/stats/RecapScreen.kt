package dev.waypoint.feature.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.stats.FlightStats
import dev.waypoint.core.model.SeatType
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RecapRoute(year: Int, onBack: () -> Unit, vm: RecapViewModel = hiltViewModel<RecapViewModel, RecapViewModel.Factory>(key = "recap-$year", creationCallback = { it.create(year) })) {
    val state by vm.state.collectAsStateWithLifecycle()
    RecapScreen(year, state.stats, state.useMiles, onBack)
}

private data class Slide(val kicker: String, val big: String, val caption: String)

private fun slides(year: Int, s: FlightStats, miles: Boolean): List<Slide> = buildList {
    fun n(d: Double) = String.format(Locale.US, "%,.0f", d)
    val dist = if (miles) "${n(GeoMath.kmToMiles(s.distanceKm))} mi" else "${n(s.distanceKm)} km"
    add(Slide("Your $year in the air", "${s.flights}", if (s.flights == 1) "flight" else "flights"))
    add(Slide("You covered", dist, String.format(Locale.US, "That's %.2f× around the Earth", s.timesAroundEarth)))
    add(Slide("Time in the air", Countdown.formatDuration(s.airborne), "${s.timeZonesCrossed} time zones crossed"))
    s.topRoutes.firstOrNull()?.let { add(Slide("Your route of the year", it.key, "flown ${it.count}×")) }
    add(Slide("You collected", "${s.airports} airports", "in ${s.countries} ${if (s.countries == 1) "country" else "countries"} · ${s.airlines} airlines"))
    s.longestByDistance?.let { add(Slide("Longest flight", it.route, it.distanceKm?.let { km -> if (miles) "${n(GeoMath.kmToMiles(km))} mi" else "${n(km)} km" } ?: "")) }
    if (s.delays.flightsWithData > 0) add(Slide("On time", "${n(s.delays.onTimePercent)} %", s.delays.worst?.let { "Worst: ${it.label}, ${it.arrivalDelayMinutes} min late" } ?: "Not a single bad delay"))
    val seat = s.seats.byType.maxByOrNull { it.value }?.key
    if (seat != null && seat != SeatType.UNKNOWN) add(Slide("You're a", seat.name.lowercase().replaceFirstChar { it.uppercase() } + " person", "${s.seats.byType[seat]} of ${s.seats.byType.values.sum()} seats"))
    if (s.redEyes > 0) add(Slide("Night owl", "${s.redEyes} red-eye" + if (s.redEyes == 1) "" else "s", "and ${s.nightFlights} night departures"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecapScreen(year: Int, stats: FlightStats?, miles: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val layer = rememberGraphicsLayer()
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("$year recap") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        if (stats == null || stats.flights == 0) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No completed flights in $year yet.", color = WaypointTheme.colors.textSecondary)
            }
            return@Scaffold
        }
        val pages = slides(year, stats, miles)
        val pager = rememberPagerState { pages.size + 1 }
        Column(Modifier.padding(padding).fillMaxSize().padding(Spacing.screenGutter), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            HorizontalPager(pager, Modifier.weight(1f), pageSpacing = 12.dp) { i ->
                if (i < pages.size) {
                    SlideCard(pages[i], i)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize()) {
                        Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) {
                            SummaryCard(year, stats, miles)
                        }
                        Spacer(Modifier.height(Spacing.lg))
                        Button(onClick = {
                            haptics.confirm()
                            scope.launch {
                                val bmp = layer.toImageBitmap().asAndroidBitmap()
                                withContext(Dispatchers.IO) { shareImage(context, bmp, year) }
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Spacer(Modifier.padding(start = Spacing.sm))
                            Text("Share image")
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size + 1) { i ->
                    Box(Modifier.padding(3.dp).height(6.dp).aspectRatio(if (i == pager.currentPage) 3f else 1f).background(if (i == pager.currentPage) WaypointTheme.colors.accent else WaypointTheme.colors.outline, CircleShape))
                }
            }
        }
    }
}

private val gradients = listOf(
    listOf(Color(0xFF1B2A4A), Color(0xFF2F6FD6)),
    listOf(Color(0xFF2A1B4A), Color(0xFF8B5CF6)),
    listOf(Color(0xFF103A30), Color(0xFF22C38E)),
    listOf(Color(0xFF4A2A12), Color(0xFFF59E0B)),
    listOf(Color(0xFF3A1020), Color(0xFFEF476F)),
)

@Composable
private fun SlideCard(s: Slide, index: Int) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(gradients[index % gradients.size]), RoundedCornerShape(28.dp)).padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(s.kicker.uppercase(), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(s.big, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold, lineHeight = 56.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(s.caption, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SummaryCard(year: Int, s: FlightStats, miles: Boolean) {
    fun n(d: Double) = String.format(Locale.US, "%,.0f", d)
    val dist = if (miles) "${n(GeoMath.kmToMiles(s.distanceKm))} mi" else "${n(s.distanceKm)} km"
    Column(
        Modifier.fillMaxWidth().aspectRatio(0.8f).background(Brush.linearGradient(listOf(Color(0xFF0C0F13), Color(0xFF1B2A4A), Color(0xFF2F6FD6))), RoundedCornerShape(28.dp)).padding(28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text("MY $year IN THE AIR", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
            Text("${s.flights} flights", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Distance", dist)
            Stat("In the air", Countdown.formatDuration(s.airborne))
            Stat("Airports · countries", "${s.airports} · ${s.countries}")
            s.topRoutes.firstOrNull()?.let { Stat("Top route", it.key) }
            if (s.delays.flightsWithData > 0) Stat("On time", "${n(s.delays.onTimePercent)} %")
        }
        Text("Waypoint", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge)
        Text(value, color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}

private fun shareImage(context: Context, bmp: Bitmap, year: Int) {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "waypoint-recap-$year.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share recap").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
