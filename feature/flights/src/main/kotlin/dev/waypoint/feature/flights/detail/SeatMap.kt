package dev.waypoint.feature.flights.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.seat.SeatTypeInference
import dev.waypoint.core.model.AircraftType
import dev.waypoint.core.model.SeatType
import java.net.URLEncoder

/**
 * A *generic* cabin slice around my row: real seat maps vary by airline and config, which is
 * why the card says so and links out to aeroLOPA for the actual layout.
 */
@Composable
internal fun SeatMapCard(seat: String, aircraft: AircraftType?, airline: String?) {
    val parsed = SeatTypeInference.parse(seat) ?: return
    val layout = aircraft?.layout ?: "3-3"
    val groups = layout.split('-').mapNotNull { it.toIntOrNull() }.ifEmpty { listOf(3, 3) }
    val total = groups.sum()
    val letters = "ABCDEFGHJK".take(total).toList()
    val myIndex = letters.indexOf(parsed.letter)
    val rows = (parsed.row - 2..parsed.row + 2).filter { it > 0 }
    val context = LocalContext.current

    SectionCard(title = "Your seat") {
        Text(
            "${aircraft?.let { "${it.manufacturer} ${it.name}" } ?: "Aircraft"} · typical $layout layout",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(Spacing.md))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HeaderRow(groups, letters)
            rows.forEach { r -> SeatRow(r, groups, highlight = if (r == parsed.row && myIndex >= 0) myIndex else -1) }
        }
        if (myIndex < 0) {
            Text(
                "Seat letter ${parsed.letter} isn't in the standard lettering for this layout — airlines letter seats differently.",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text("Generic diagram — your airline's layout may differ.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        TextButton(onClick = {
            val q = URLEncoder.encode("aerolopa ${airline.orEmpty()} ${aircraft?.name ?: ""} seat map", "UTF-8")
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")))
        }) { Text("Open seat map on aeroLOPA") }
    }
}

private val SEAT = 26.dp
private val AISLE = 18.dp

@Composable
private fun HeaderRow(groups: List<Int>, letters: List<Char>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(28.dp))
        var i = 0
        groups.forEachIndexed { g, size ->
            if (g > 0) Spacer(Modifier.width(AISLE))
            repeat(size) {
                Text(letters.getOrElse(i) { ' ' }.toString(), modifier = Modifier.width(SEAT + 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = WaypointTheme.colors.textTertiary)
                i++
            }
        }
    }
}

@Composable
private fun SeatRow(row: Int, groups: List<Int>, highlight: Int) {
    val total = groups.sum()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$row", modifier = Modifier.width(28.dp), style = MaterialTheme.typography.labelSmall, color = WaypointTheme.colors.textTertiary)
        var i = 0
        groups.forEachIndexed { g, size ->
            if (g > 0) Spacer(Modifier.width(AISLE))
            repeat(size) {
                val type = SeatTypeInference.classify(i, groups)
                Seat(selected = i == highlight, type = type)
                Spacer(Modifier.width(4.dp))
                i++
            }
        }
        check(i == total)
    }
}

@Composable
private fun Seat(selected: Boolean, type: SeatType) {
    val c = WaypointTheme.colors
    val fill = when {
        selected -> c.accent
        type == SeatType.WINDOW -> c.surfaceRaised
        else -> c.surface
    }
    Box(
        Modifier.size(SEAT).background(fill, RoundedCornerShape(6.dp)).border(1.dp, if (selected) c.accent else c.outline, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Text("●", color = c.onAccent, fontSize = 10.sp)
    }
}
