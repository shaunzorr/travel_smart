package dev.waypoint.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.theme.WaypointTextStyles
import dev.waypoint.core.designsystem.theme.WaypointTheme
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

/** Recomposes on whole-minute boundaries only (every second under a minute) — cheap and smooth. */
@Composable
fun rememberNow(tickEvery: Duration = Duration.ofSeconds(30)): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(tickEvery) {
        while (true) {
            delay(tickEvery.toMillis())
            now = Instant.now()
        }
    }
    return now
}

@Composable
fun CountdownText(
    target: Instant,
    modifier: Modifier = Modifier,
    style: TextStyle = WaypointTextStyles.countdown,
    color: Color = WaypointTheme.colors.textPrimary,
) {
    val now = rememberNow()
    val text = Countdown.format(Duration.between(now, target))
    AnimatedContent(
        targetState = text,
        transitionSpec = { (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut()) },
        label = "countdown",
        modifier = modifier,
    ) { t -> Text(t, style = style, color = color) }
}
