package dev.waypoint.feature.flights.passport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.waypoint.core.domain.passport.PassportStamp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class StampShape { DOUBLE_CIRCLE, RECTANGLE, OVAL, OCTAGON }

/** Ink colours of real border stamps: blues, reds, greens, purples, browns. */
private val INKS = listOf(
    Color(0xFF1F4E9C), Color(0xFFB3261E), Color(0xFF2E7D32), Color(0xFF6A1B9A),
    Color(0xFF00796B), Color(0xFF8D4E2A), Color(0xFFAD1457), Color(0xFF37474F),
)

private val DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

/** Looks for a stamp: the same country always gets the same ink and shape; each entry its own tilt. */
private data class StampStyle(val ink: Color, val shape: StampShape, val tiltDeg: Float)

private fun styleFor(s: PassportStamp): StampStyle {
    val h = abs(s.countryCode.hashCode())
    val tilt = ((abs((s.flightId * 7919 + h).toInt()) % 19) - 9).toFloat() // -9°..+9°
    return StampStyle(INKS[h % INKS.size], StampShape.entries[(h / INKS.size) % StampShape.entries.size], tilt)
}

/**
 * A border-entry stamp: ink outline in the country's shape, then ENTRY, the country, the date,
 * and the arrival airport with the flight. Slightly transparent and tilted, as if pressed by hand.
 */
@Composable
internal fun Stamp(stamp: PassportStamp, modifier: Modifier = Modifier, size: Dp = 140.dp) {
    val style = styleFor(stamp)
    val ink = style.ink
    Box(modifier.size(size).rotate(style.tiltDeg).alpha(0.88f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawOutline(style.shape, ink) }
        val inset = when (style.shape) { StampShape.RECTANGLE -> 12.dp; StampShape.OVAL -> 16.dp; else -> 22.dp }
        Column(Modifier.padding(horizontal = inset), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ENTRY", color = ink, fontSize = 9.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text(
                stamp.countryName.uppercase(Locale.ENGLISH),
                color = ink, fontSize = if (stamp.countryName.length > 12) 12.sp else 15.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(stamp.date.format(DATE).uppercase(Locale.ENGLISH), color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text("${stamp.airportCode} · ${stamp.flightLabel}", color = ink, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
}

private fun DrawScope.drawOutline(shape: StampShape, ink: Color) {
    val outer = Stroke(width = 3.dp.toPx())
    val inner = Stroke(width = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
    val gap = 5.dp.toPx()
    when (shape) {
        StampShape.DOUBLE_CIRCLE -> {
            val r = size.minDimension / 2 - outer.width
            drawCircle(ink, r, style = outer)
            drawCircle(ink, r - gap, style = inner)
        }
        StampShape.RECTANGLE -> {
            val h = size.height * 0.62f
            val top = (size.height - h) / 2
            drawRoundRect(ink, Offset(outer.width, top), Size(size.width - 2 * outer.width, h), CornerRadius(8f), style = outer)
            drawRoundRect(ink, Offset(outer.width + gap, top + gap), Size(size.width - 2 * (outer.width + gap), h - 2 * gap), CornerRadius(4f), style = inner)
        }
        StampShape.OVAL -> {
            val h = size.height * 0.72f
            val top = (size.height - h) / 2
            drawOval(ink, Offset(outer.width, top), Size(size.width - 2 * outer.width, h), style = outer)
            drawOval(ink, Offset(outer.width + gap, top + gap), Size(size.width - 2 * (outer.width + gap), h - 2 * gap), style = inner)
        }
        StampShape.OCTAGON -> {
            val r = size.minDimension / 2 - outer.width
            drawPath(polygon(8, r, center), ink, style = outer)
            drawPath(polygon(8, r - gap, center), ink, style = inner)
        }
    }
}

private fun polygon(sides: Int, r: Float, c: Offset): Path = Path().apply {
    for (i in 0 until sides) {
        val a = Math.PI * 2 * i / sides + Math.PI / sides
        val p = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}
