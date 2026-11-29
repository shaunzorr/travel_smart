package dev.waypoint.feature.flights.detail

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.component.rememberHaptics
import dev.waypoint.core.designsystem.component.rememberNow
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.position.FlightPhase
import dev.waypoint.core.domain.position.PositionBasis
import dev.waypoint.core.domain.position.PositionEstimator
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.Flight
import dev.waypoint.core.ui.TimeDisplay
import dev.waypoint.core.ui.map.FlightMap
import dev.waypoint.core.ui.map.MapPlane
import dev.waypoint.core.ui.map.MapRoute
import dev.waypoint.core.ui.map.gpsProviderEnabled
import dev.waypoint.core.ui.map.hasLocationPermission
import dev.waypoint.core.ui.map.rememberGpsFix
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * The flight's route and where the aircraft is now. Position sources, best first: phone GPS
 * (works in flight mode), reported takeoff, the user's "I've taken off" tap, then times.
 */
@Composable
internal fun RouteCard(
    f: Flight,
    geo: FlightGeo,
    useMiles: Boolean,
    times: TimeDisplay,
    nearest: suspend (LatLon) -> Pair<Airport, Double>?,
    onTakeoff: (Instant?) -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val now = rememberNow(Duration.ofSeconds(15))
    val live = f.live
    var gpsOn by rememberSaveable(f.id) { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> gpsOn = granted }
    val gps = rememberGpsFix(gpsOn)
    val lastSeenOnGround = f.lastPolledAt.takeIf { !live.hasDeparted && f.manualTakeoffAt == null }
    val estimate = remember(live, geo, now, gps, f.manualTakeoffAt, lastSeenOnGround) {
        PositionEstimator.estimate(geo.origin, geo.destination, live, now, f.manualTakeoffAt, lastSeenOnGround, gps)
    }
    val total = remember(geo) { GeoMath.greatCircleKm(geo.origin.lat, geo.origin.lon, geo.destination.lat, geo.destination.lon) }
    var near by remember { mutableStateOf<Pair<Airport, Double>?>(null) }
    val airborne = estimate?.phase == FlightPhase.AIRBORNE
    LaunchedEffect(airborne, (estimate?.progress ?: 0.0).times(50).toInt()) {
        near = if (airborne) nearest(estimate!!.position) else null
    }
    // GPS says we're flying and nothing else knows yet: record the takeoff automatically.
    LaunchedEffect(gps?.groundSpeedMps) {
        val speed = gps?.groundSpeedMps ?: return@LaunchedEffect
        if (speed >= PositionEstimator.AIRBORNE_SPEED_MPS && f.manualTakeoffAt == null && live.actualTakeoff == null && !live.hasLanded) {
            onTakeoff(gps.at)
        }
    }
    fun dist(km: Double) = if (useMiles) String.format(Locale.US, "%,.0f mi", GeoMath.kmToMiles(km)) else String.format(Locale.US, "%,.0f km", km)

    val dep = live.departure.best
    val arr = live.arrival.best
    val inWindow = dep != null && arr != null && !live.hasLanded &&
        now.isAfter(dep.minus(Duration.ofHours(1))) && now.isBefore((estimate?.landing ?: arr).plus(Duration.ofHours(1)))

    SectionCard(title = if (airborne) "Where you are" else "Route") {
        FlightMap(
            points = listOf(geo.origin, geo.destination),
            routes = listOf(MapRoute(geo.origin, geo.destination)),
            plane = estimate?.takeIf { it.phase == FlightPhase.AIRBORNE || it.basis == PositionBasis.GPS }?.let { MapPlane(it.position, it.bearing, it.progress) },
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
            Text(
                "Landing about ${times.local(estimate.landing.plus(PositionEstimator.TAXI_IN), f.destination.timeZone)} at the gate",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textSecondary,
            )
            if (estimate.basis == PositionBasis.GPS) {
                val parts = listOfNotNull(
                    estimate.altitudeM?.let { String.format(Locale.US, "%,.0f m", it) },
                    estimate.groundSpeedKmh?.let { String.format(Locale.US, "%,.0f km/h", it) },
                )
                if (parts.isNotEmpty()) Text("GPS · " + parts.joinToString(" · "), style = MaterialTheme.typography.titleSmall, color = WaypointTheme.colors.statusOnTime)
            }
            near?.let { (a, km) ->
                Text(
                    if (km < 60) "Near ${a.city ?: a.name}" else "About ${dist(km)} from ${a.city ?: a.name} (${a.code})",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else if (estimate?.phase == FlightPhase.HOLDING) {
            Text(
                "Still on the ground per the latest data" + (f.lastPolledAt?.let { " (checked ${Countdown.format(Duration.between(it, now))} ago)" } ?: "") +
                    ". Tap “I've taken off” when you're up.",
                style = MaterialTheme.typography.bodyMedium,
                color = WaypointTheme.colors.statusMinorDelay,
            )
        } else {
            Text("${dist(total)} great-circle", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        }

        if (inWindow) {
            Spacer(Modifier.height(Spacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    live.actualTakeoff != null -> Unit
                    f.manualTakeoffAt != null -> {
                        Text(
                            "Takeoff ${times.local(f.manualTakeoffAt!!, f.origin.timeZone)} (set by you)",
                            style = MaterialTheme.typography.bodySmall,
                            color = WaypointTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { haptics.reject(); onTakeoff(null) }) { Text("Undo") }
                    }
                    else -> FilledTonalButton(onClick = { haptics.confirm(); onTakeoff(Instant.now()) }) {
                        Icon(Icons.Rounded.FlightTakeoff, null)
                        Spacer(Modifier.width(Spacing.sm))
                        Text("I've taken off")
                    }
                }
                if (f.manualTakeoffAt == null) Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = gpsOn,
                    onClick = {
                        when {
                            gpsOn -> gpsOn = false
                            hasLocationPermission(context) -> gpsOn = true
                            else -> permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    },
                    leadingIcon = { Icon(Icons.Rounded.GpsFixed, null, Modifier.width(18.dp)) },
                    label = { Text("GPS") },
                )
            }
            if (gpsOn) {
                Text(
                    when {
                        !gpsProviderEnabled(context) -> "Turn on Location in quick settings — GPS works in flight mode."
                        gps == null -> "Waiting for a GPS fix… works best in a window seat."
                        else -> "Using your phone's GPS (stays on this phone)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WaypointTheme.colors.textTertiary,
                )
            }
        }
        if (estimate != null && airborne && estimate.basis != PositionBasis.GPS) {
            Text(
                when (estimate.basis) {
                    PositionBasis.REPORTED -> "Estimated from the reported takeoff time along the great-circle route."
                    PositionBasis.MANUAL -> "Estimated from your takeoff time along the great-circle route."
                    else -> "Estimated from schedule and latest data — tap “I've taken off” or turn on GPS for accuracy."
                },
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
        }
    }
}
