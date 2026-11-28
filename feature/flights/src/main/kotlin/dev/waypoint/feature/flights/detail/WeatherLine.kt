package dev.waypoint.feature.flights.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.WeatherCondition
import dev.waypoint.core.model.WeatherForecast
import kotlin.math.roundToInt

private fun WeatherCondition.label() = when (this) {
    WeatherCondition.CLEAR -> "☀️ Clear"
    WeatherCondition.PARTLY_CLOUDY -> "🌤 Partly cloudy"
    WeatherCondition.CLOUDY -> "☁️ Cloudy"
    WeatherCondition.FOG -> "🌫 Fog"
    WeatherCondition.DRIZZLE -> "🌦 Drizzle"
    WeatherCondition.RAIN -> "🌧 Rain"
    WeatherCondition.FREEZING_RAIN -> "🧊 Freezing rain"
    WeatherCondition.SNOW -> "🌨 Snow"
    WeatherCondition.SHOWERS -> "🌦 Showers"
    WeatherCondition.THUNDERSTORM -> "⛈ Thunderstorms"
    WeatherCondition.UNKNOWN -> "Weather"
}

@Composable
internal fun WeatherLine(w: WeatherForecast, label: String) {
    val parts = listOfNotNull(
        "${w.condition.label()} ${w.temperatureC.roundToInt()}°C",
        w.precipitationProbability?.takeIf { it >= 10 }?.let { "$it% rain" },
        w.windKmh?.let { "wind ${it.roundToInt()} km/h" },
    )
    Text("$label: " + parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
}
