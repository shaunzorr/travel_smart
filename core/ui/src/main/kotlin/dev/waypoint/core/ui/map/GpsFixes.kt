package dev.waypoint.core.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.domain.position.GpsFix
import java.time.Instant

fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Raw GPS fixes from the satellite receiver (LocationManager.GPS_PROVIDER): works in flight
 * mode with no network and no Play Services. Listens only while [enabled] and this composable
 * is on screen. Nothing is stored or sent anywhere.
 */
@SuppressLint("MissingPermission")
@Composable
fun rememberGpsFix(enabled: Boolean): GpsFix? {
    val context = LocalContext.current
    var fix by remember { mutableStateOf<GpsFix?>(null) }
    DisposableEffect(enabled) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (!enabled || lm == null || !hasLocationPermission(context) || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return@DisposableEffect onDispose { }
        }
        val listener = LocationListener { loc: Location ->
            fix = GpsFix(
                position = LatLon(loc.latitude, loc.longitude),
                at = Instant.ofEpochMilli(loc.time),
                groundSpeedMps = if (loc.hasSpeed()) loc.speed.toDouble() else null,
                bearing = if (loc.hasBearing()) loc.bearing.toDouble() else null,
                altitudeM = if (loc.hasAltitude()) loc.altitude else null,
            )
        }
        lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let(listener::onLocationChanged)
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3_000L, 0f, listener, Looper.getMainLooper())
        onDispose { lm.removeUpdates(listener) }
    }
    return fix
}

fun gpsProviderEnabled(context: Context): Boolean =
    context.getSystemService(LocationManager::class.java)?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
