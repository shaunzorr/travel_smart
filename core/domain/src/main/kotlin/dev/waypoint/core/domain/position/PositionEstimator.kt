package dev.waypoint.core.domain.position

import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.model.FlightLiveData
import java.time.Duration
import java.time.Instant

enum class FlightPhase { AT_GATE, TAXIING, AIRBORNE, LANDED }

data class PositionEstimate(
    val phase: FlightPhase,
    val position: LatLon,
    /** 0 = at origin, 1 = at destination, by distance along the route. */
    val progress: Double,
    val bearing: Double,
    val flownKm: Double,
    val remainingKm: Double,
    val takeoff: Instant,
    val landing: Instant,
    /** True when both takeoff and landing times are real (reported), not assumed. */
    val basedOnActuals: Boolean,
)

/**
 * Where is the plane? A fully offline guess from times alone: no ADS-B, no network.
 *
 * Takeoff = reported wheels-off, else gate departure + [TAXI_OUT]. Landing = reported touchdown,
 * else expected arrival − [TAXI_IN]. Between them the aircraft moves linearly in time along the
 * great circle. Real flights climb/descend slower and don't fly perfect great circles (airways,
 * winds), so mid-flight error of a few hundred km is normal; the UI labels this as an estimate.
 */
object PositionEstimator {
    val TAXI_OUT: Duration = Duration.ofMinutes(15)
    val TAXI_IN: Duration = Duration.ofMinutes(8)

    fun estimate(origin: LatLon, destination: LatLon, live: FlightLiveData, now: Instant): PositionEstimate? {
        val gateOut = live.departure.actual ?: live.departure.best ?: return null
        val gateIn = live.arrival.best ?: return null
        val takeoff = live.actualTakeoff ?: gateOut.plus(TAXI_OUT)
        val landing = live.actualLanding ?: gateIn.minus(TAXI_IN)
        if (!landing.isAfter(takeoff)) return null
        val totalKm = GeoMath.greatCircleKm(origin.lat, origin.lon, destination.lat, destination.lon)
        val actuals = live.actualTakeoff != null && live.actualLanding != null

        val (phase, progress) = when {
            live.hasLanded || !now.isBefore(landing) -> FlightPhase.LANDED to 1.0
            now.isBefore(takeoff) -> (if (live.departure.actual != null && now.isAfter(gateOut)) FlightPhase.TAXIING else FlightPhase.AT_GATE) to 0.0
            else -> FlightPhase.AIRBORNE to Duration.between(takeoff, now).toMillis().toDouble() / Duration.between(takeoff, landing).toMillis()
        }
        val position = pointAt(origin, destination, progress)
        val ahead = if (progress < 1.0) destination else pointAt(origin, destination, 0.999)
        val bearing = if (progress < 1.0) GeoMath.bearing(position.lat, position.lon, ahead.lat, ahead.lon)
        else GeoMath.bearing(ahead.lat, ahead.lon, destination.lat, destination.lon)
        return PositionEstimate(
            phase = phase,
            position = position,
            progress = progress,
            bearing = bearing,
            flownKm = totalKm * progress,
            remainingKm = totalKm * (1 - progress),
            takeoff = takeoff,
            landing = landing,
            basedOnActuals = actuals,
        )
    }

    private fun pointAt(a: LatLon, b: LatLon, f: Double): LatLon {
        if (f <= 0) return a
        if (f >= 1) return b
        val steps = 1000
        return GreatCircle.path(a, b, steps)[(f * steps).toInt().coerceIn(0, steps)]
    }
}
