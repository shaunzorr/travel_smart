package dev.waypoint.core.domain.position

import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.model.FlightLiveData
import java.time.Duration
import java.time.Instant

enum class FlightPhase { AT_GATE, HOLDING, TAXIING, AIRBORNE, LANDED }

/** Where the position came from, most to least trustworthy. */
enum class PositionBasis { GPS, REPORTED, MANUAL, ESTIMATED }

/** A phone GPS fix (works in flight mode: GPS needs no network). */
data class GpsFix(
    val position: LatLon,
    val at: Instant,
    val groundSpeedMps: Double?,
    val bearing: Double?,
    val altitudeM: Double?,
)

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
    val basis: PositionBasis,
    /** Ground speed in km/h when GPS provides it. */
    val groundSpeedKmh: Double? = null,
    val altitudeM: Double? = null,
) {
    val basedOnActuals: Boolean get() = basis == PositionBasis.REPORTED
}

/**
 * Where is the plane? Offline, in priority order:
 *  1. A fresh phone GPS fix: real position; ETA from real ground speed.
 *  2. Reported wheels-off (provider), or the user's "I've taken off" tap.
 *  3. Times alone: takeoff = gate departure + [TAXI_OUT], but never earlier than the last time
 *     fresh data showed the plane still on the ground. Landing = takeoff + the planned airborne
 *     time (so a late departure lands late), or the provider's estimate if that's later.
 *
 * If data less than [FRESH_GROUND_DATA] old says "not departed" and nothing else says otherwise,
 * the plane stays at the gate: the estimate must never fly a parked aircraft.
 */
object PositionEstimator {
    val TAXI_OUT: Duration = Duration.ofMinutes(15)
    val TAXI_IN: Duration = Duration.ofMinutes(8)
    val FRESH_GROUND_DATA: Duration = Duration.ofMinutes(25)
    val GPS_MAX_AGE: Duration = Duration.ofMinutes(3)
    /** Above ~250 km/h you're flying, not taxiing. */
    const val AIRBORNE_SPEED_MPS = 70.0
    private val MIN_AIRBORNE: Duration = Duration.ofMinutes(20)

    fun estimate(
        origin: LatLon,
        destination: LatLon,
        live: FlightLiveData,
        now: Instant,
        manualTakeoff: Instant? = null,
        lastSeenOnGround: Instant? = null,
        gps: GpsFix? = null,
    ): PositionEstimate? {
        val gateOut = live.departure.actual ?: live.departure.best ?: return null
        val gateIn = live.arrival.best ?: return null
        val expectedTakeoff = gateOut.plus(TAXI_OUT)
        val expectedLanding = gateIn.minus(TAXI_IN)
        val planned = Duration.between(expectedTakeoff, expectedLanding).let { if (it < MIN_AIRBORNE) MIN_AIRBORNE else it }
        val totalKm = GeoMath.greatCircleKm(origin.lat, origin.lon, destination.lat, destination.lon)

        val (takeoff, basis) = when {
            live.actualTakeoff != null -> live.actualTakeoff!! to PositionBasis.REPORTED
            manualTakeoff != null -> manualTakeoff to PositionBasis.MANUAL
            live.departure.actual != null -> expectedTakeoff to PositionBasis.ESTIMATED
            lastSeenOnGround != null && lastSeenOnGround.plus(Duration.ofMinutes(5)).isAfter(expectedTakeoff) ->
                lastSeenOnGround.plus(Duration.ofMinutes(5)) to PositionBasis.ESTIMATED
            else -> expectedTakeoff to PositionBasis.ESTIMATED
        }
        var landing = live.actualLanding ?: maxOf(expectedLanding, takeoff.plus(planned))

        // 1. GPS: authoritative while fresh.
        val fix = gps?.takeIf { Duration.between(it.at, now).abs() <= GPS_MAX_AGE }
        if (fix != null && !live.hasLanded) {
            val fromOrigin = GeoMath.greatCircleKm(origin.lat, origin.lon, fix.position.lat, fix.position.lon)
            val toDest = GeoMath.greatCircleKm(fix.position.lat, fix.position.lon, destination.lat, destination.lon)
            val progress = (fromOrigin / (fromOrigin + toDest).coerceAtLeast(1e-6)).coerceIn(0.0, 1.0)
            val speed = fix.groundSpeedMps
            val flying = speed != null && speed >= AIRBORNE_SPEED_MPS
            if (flying) {
                val eta = now.plusSeconds((toDest * 1000 / speed!!).toLong()).plus(Duration.ofMinutes(5)) // descent/approach slack
                // Trust GPS ETA, within reason (wind can't make a 6h flight take 1h).
                if (Duration.between(eta, landing).abs() < planned) landing = eta
            }
            return PositionEstimate(
                phase = if (flying) FlightPhase.AIRBORNE else if (progress > 0.95) FlightPhase.LANDED else FlightPhase.TAXIING,
                position = fix.position,
                progress = progress,
                bearing = fix.bearing ?: GeoMath.bearing(fix.position.lat, fix.position.lon, destination.lat, destination.lon),
                flownKm = fromOrigin,
                remainingKm = toDest,
                takeoff = takeoff,
                landing = landing,
                basis = PositionBasis.GPS,
                groundSpeedKmh = speed?.times(3.6),
                altitudeM = fix.altitudeM,
            )
        }

        // 2./3. Time-based.
        val confirmedOnGround = !live.hasDeparted && manualTakeoff == null && live.actualTakeoff == null &&
            lastSeenOnGround != null && Duration.between(lastSeenOnGround, now) < FRESH_GROUND_DATA
        val (phase, progress) = when {
            live.hasLanded || !now.isBefore(landing) -> FlightPhase.LANDED to 1.0
            confirmedOnGround -> (if (now.isAfter(expectedTakeoff)) FlightPhase.HOLDING else FlightPhase.AT_GATE) to 0.0
            now.isBefore(takeoff) -> (if (live.departure.actual != null && now.isAfter(gateOut)) FlightPhase.TAXIING else FlightPhase.AT_GATE) to 0.0
            else -> FlightPhase.AIRBORNE to Duration.between(takeoff, now).toMillis().toDouble() / Duration.between(takeoff, landing).toMillis()
        }
        val position = pointAt(origin, destination, progress)
        val bearing = if (progress < 1.0) GeoMath.bearing(position.lat, position.lon, destination.lat, destination.lon)
        else pointAt(origin, destination, 0.999).let { GeoMath.bearing(it.lat, it.lon, destination.lat, destination.lon) }
        return PositionEstimate(phase, position, progress, bearing, totalKm * progress, totalKm * (1 - progress), takeoff, landing, basis)
    }

    /**
     * Takeoff/landing only (no geometry) for surfaces without coordinates, e.g. cards and the
     * widget. Same rules as [estimate]. Returns null when there are no times at all.
     */
    fun times(live: FlightLiveData, manualTakeoff: Instant? = null, lastSeenOnGround: Instant? = null): Pair<Instant, Instant>? {
        val gateOut = live.departure.actual ?: live.departure.best ?: return null
        val gateIn = live.arrival.best ?: return null
        val expectedTakeoff = gateOut.plus(TAXI_OUT)
        val expectedLanding = gateIn.minus(TAXI_IN)
        val planned = Duration.between(expectedTakeoff, expectedLanding).let { if (it < MIN_AIRBORNE) MIN_AIRBORNE else it }
        val takeoff = live.actualTakeoff ?: manualTakeoff ?: when {
            live.departure.actual != null -> expectedTakeoff
            lastSeenOnGround != null && lastSeenOnGround.plus(Duration.ofMinutes(5)).isAfter(expectedTakeoff) -> lastSeenOnGround.plus(Duration.ofMinutes(5))
            else -> expectedTakeoff
        }
        return takeoff to (live.actualLanding ?: maxOf(expectedLanding, takeoff.plus(planned)))
    }

    private fun pointAt(a: LatLon, b: LatLon, f: Double): LatLon {
        if (f <= 0) return a
        if (f >= 1) return b
        val steps = 1000
        return GreatCircle.path(a, b, steps)[(f * steps).toInt().coerceIn(0, steps)]
    }
}
