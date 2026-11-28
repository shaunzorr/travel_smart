package dev.waypoint.feature.flights.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberNow
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.position.FlightPhase
import dev.waypoint.core.domain.position.PositionEstimator
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.Flight
import dev.waypoint.core.ui.map.FlightMap
import dev.waypoint.core.ui.map.MapPlane
import dev.waypoint.core.ui.map.MapRoute
import java.time.Duration
import java.util.Locale

/**
 * The flight's route, with an offline estimate of where the aircraft is right now
 * (time-based along the great circle — no live data needed in the air).
 */
@Composable
internal fun RouteCard(f: Flight, geo: FlightGeo, useMiles: Boolean, nearest: suspend (LatLon) -> Pair<Airport, Double>?) {
    val now = rememberNow(Duration.ofSeconds(20))
    val estimate = remember(f.live, geo, now) { PositionEstimator.estimate(geo.origin, geo.destination, f.live, now) }
    val total = remember(geo) { GeoMath.greatCircleKm(geo.origin.lat, geo.origin.lon, geo.destination.lat, geo.destination.lon) }
    var near by remember { mutableStateOf<Pair<Airport, Double>?>(null) }
    val airborne = estimate?.phase == FlightPhase.AIRBORNE
    LaunchedEffect(airborne, (estimate?.progress ?: 0.0).times(50).toInt()) {
        near = if (airborne) nearest(estimate!!.position) else null
    }
    fun dist(km: Double) = if (useMiles) String.format(Locale.US, "%,.0f mi", GeoMath.kmToMiles(km)) else String.format(Locale.US, "%,.0f km", km)

    SectionCard(title = if (airborne) "Where you are (estimate)" else "Route") {
        FlightMap(
            points = listOf(geo.origin, geo.destination),
            routes = listOf(MapRoute(geo.origin, geo.destination)),
            plane = estimate?.takeIf { it.phase == FlightPhase.AIRBORNE }?.let { MapPlane(it.position, it.bearing, it.progress) },
            labels = geo.labels,
            padDegrees = 6.0,
        )
        Spacer(Modifier.height(Spacing.sm))
        if (estimate != null && airborne) {
            LinearProgressIndicator(progress = { estimate.progress.toFloat() }, modifier = Modifier.fillMaxWidth(), trackColor = WaypointTheme.colors.outline)
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoTile("Flown", dist(estimate.flownKm))
                InfoTile("To go", dist(estimate.remainingKm))
                InfoTile("Lands in", Countdown.format(Duration.between(now, estimate.landing)))
            }
            near?.let { (a, km) ->
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    if (km < 60) "Near ${a.city ?: a.name}" else "About ${dist(km)} from ${a.city ?: a.name} (${a.code})",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Estimated from ${if (estimate.basedOnActuals) "reported" else "expected"} times along the great-circle route — works offline, but real routes and speeds vary.",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
        } else {
            Text("${dist(total)} great-circle", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }
    }
}
