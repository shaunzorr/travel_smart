package dev.waypoint.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.padding
import dev.waypoint.core.designsystem.theme.WaypointTheme

/**
 * Airline identity on cards. A coloured monogram is always drawn (offline, no trademarks);
 * with [showLogo] the real logo is layered on top from Google Flights' public logo CDN.
 * That URL is unofficial — if it ever stops working, the monogram simply stays visible.
 */
@Composable
fun AirlineBadge(iata: String?, showLogo: Boolean, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val code = iata?.uppercase()
    var logoLoaded by remember(code, showLogo) { mutableStateOf(false) }
    Box(modifier.size(size).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        if (!logoLoaded) {
            Box(Modifier.size(size).background(monogramColor(code)), contentAlignment = Alignment.Center) {
                Text(code ?: "✈", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp)
            }
        }
        if (showLogo && code != null && code.length == 2) {
            AsyncImage(
                model = "https://www.gstatic.com/flights/airline_logos/70px/$code.png",
                contentDescription = "$code logo",
                contentScale = ContentScale.Fit,
                onSuccess = { logoLoaded = true },
                // Dark tile matching the app surface (logos are transparent PNGs), not a white box.
                modifier = Modifier.size(size).background(if (logoLoaded) WaypointTheme.colors.surfaceRaised else Color.Transparent).padding(3.dp),
            )
        }
    }
}

/** Stable per-airline colour from the code, in a palette that reads well in dark mode. */
private fun monogramColor(code: String?): Color {
    val palette = listOf(0xFF2F6FD6, 0xFF8B5CF6, 0xFF0F9D8A, 0xFFD9480F, 0xFFC2255C, 0xFF5C7CFA, 0xFF2B8A3E, 0xFFE67700)
    val i = ((code?.hashCode() ?: 0) and 0x7fffffff) % palette.size
    return Color(palette[i])
}
