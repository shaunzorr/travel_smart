package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.domain.position.FlightPhase
import dev.waypoint.core.domain.position.GpsFix
import dev.waypoint.core.domain.position.PositionBasis
import dev.waypoint.core.domain.position.PositionEstimator
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import java.time.Instant
import org.junit.Test

class PositionEstimatorTest {
    private val per = LatLon(-31.94, 115.97)
    private val mnl = LatLon(14.51, 121.02)
    private val out = Instant.parse("2026-03-10T15:55:00Z")
    private val inn = Instant.parse("2026-03-10T21:20:00Z")
    private val live = FlightLiveData(FlightStatus.SCHEDULED, EventTimes(out), EventTimes(inn))

    @Test fun `before departure the plane is at the gate`() {
        val e = PositionEstimator.estimate(per, mnl, live, out.minusSeconds(600))!!
        assertThat(e.phase).isEqualTo(FlightPhase.AT_GATE)
        assertThat(e.progress).isEqualTo(0.0)
        assertThat(e.position).isEqualTo(per)
        // Heading roughly north towards Manila.
        assertThat(e.bearing).isIn(com.google.common.collect.Range.closed(0.0, 20.0))
    }

    @Test fun `halfway in time is halfway along the route`() {
        val takeoff = out.plus(PositionEstimator.TAXI_OUT)
        val landing = inn.minus(PositionEstimator.TAXI_IN)
        val mid = takeoff.plusMillis(java.time.Duration.between(takeoff, landing).toMillis() / 2)
        val e = PositionEstimator.estimate(per, mnl, live.copy(status = FlightStatus.EN_ROUTE, departure = EventTimes(out, actual = out)), mid)!!
        assertThat(e.phase).isEqualTo(FlightPhase.AIRBORNE)
        assertThat(e.progress).isWithin(0.001).of(0.5)
        val total = GeoMath.greatCircleKm(per.lat, per.lon, mnl.lat, mnl.lon)
        assertThat(e.flownKm).isWithin(5.0).of(total / 2)
        val fromPer = GeoMath.greatCircleKm(per.lat, per.lon, e.position.lat, e.position.lon)
        assertThat(fromPer).isWithin(15.0).of(total / 2)
        assertThat(e.basedOnActuals).isFalse()
    }

    @Test fun `actual takeoff and landing are used when known`() {
        val takeoff = Instant.parse("2026-03-10T16:27:00Z")
        val landing = Instant.parse("2026-03-10T21:19:00Z")
        val airborne = live.copy(status = FlightStatus.EN_ROUTE, departure = EventTimes(out, actual = out), actualTakeoff = takeoff)
        val e = PositionEstimator.estimate(per, mnl, airborne, takeoff.plusSeconds(60))!!
        assertThat(e.takeoff).isEqualTo(takeoff)
        assertThat(e.progress).isLessThan(0.01)
        assertThat(e.basis).isEqualTo(PositionBasis.REPORTED) // reported wheels-off drives the estimate
        val landed = airborne.copy(actualLanding = landing, status = FlightStatus.LANDED)
        val l = PositionEstimator.estimate(per, mnl, landed, landing.plusSeconds(60))!!
        assertThat(l.basedOnActuals).isTrue()
        assertThat(l.phase).isEqualTo(FlightPhase.LANDED)
    }

    @Test fun `delayed departure keeps the plane at the gate`() {
        val delayed = live.copy(departure = EventTimes(out, out.plusSeconds(3600)), arrival = EventTimes(inn, inn.plusSeconds(3600)))
        assertThat(PositionEstimator.estimate(per, mnl, delayed, out.plusSeconds(1800))!!.phase).isEqualTo(FlightPhase.AT_GATE)
    }

    @Test fun `after landing time it is at the destination`() {
        val e = PositionEstimator.estimate(per, mnl, live, inn.plusSeconds(60))!!
        assertThat(e.phase).isEqualTo(FlightPhase.LANDED)
        assertThat(e.position).isEqualTo(mnl)
        assertThat(e.remainingKm).isWithin(1e-6).of(0.0)
    }

    @Test fun `no times means no estimate`() {
        assertThat(PositionEstimator.estimate(per, mnl, live.copy(departure = EventTimes(null)), out)).isNull()
    }
}

class PositionEstimatorDelayTest {
    private val per = dev.waypoint.core.common.geo.LatLon(-31.94, 115.97)
    private val mnl = dev.waypoint.core.common.geo.LatLon(14.51, 121.02)
    private val out = java.time.Instant.parse("2026-03-10T15:55:00Z")
    private val inn = java.time.Instant.parse("2026-03-10T21:20:00Z")
    // Provider never updated the estimate: still says on time.
    private val stale = dev.waypoint.core.model.FlightLiveData(
        dev.waypoint.core.model.FlightStatus.SCHEDULED,
        dev.waypoint.core.model.EventTimes(out, out),
        dev.waypoint.core.model.EventTimes(inn, inn),
    )
    private fun min(m: Long) = java.time.Duration.ofMinutes(m)

    @org.junit.Test fun `fresh data saying not departed keeps the plane at the gate even past the estimate`() {
        val now = out.plus(min(50))
        val e = PositionEstimator.estimate(per, mnl, stale, now, lastSeenOnGround = now.minus(min(5)))!!
        com.google.common.truth.Truth.assertThat(e.phase).isEqualTo(FlightPhase.HOLDING)
        com.google.common.truth.Truth.assertThat(e.progress).isEqualTo(0.0)
    }

    @org.junit.Test fun `once data goes stale, takeoff is no earlier than last seen on the ground and landing shifts`() {
        val lastSeen = out.plus(min(60)) // still parked an hour late
        val now = lastSeen.plus(min(90))  // offline in the air
        val e = PositionEstimator.estimate(per, mnl, stale, now, lastSeenOnGround = lastSeen)!!
        com.google.common.truth.Truth.assertThat(e.takeoff).isEqualTo(lastSeen.plus(min(5)))
        // planned airborne = (21:20-8m) - (15:55+15m) = 5h02m, from the later takeoff
        com.google.common.truth.Truth.assertThat(e.landing).isEqualTo(lastSeen.plus(min(5)).plus(min(302)))
        com.google.common.truth.Truth.assertThat(e.phase).isEqualTo(FlightPhase.AIRBORNE)
        com.google.common.truth.Truth.assertThat(e.progress).isWithin(0.01).of(85.0 / 302)
    }

    @org.junit.Test fun `manual takeoff wins over stale data and shifts landing`() {
        val tap = out.plus(min(75))
        val e = PositionEstimator.estimate(per, mnl, stale, tap.plus(min(30)), manualTakeoff = tap, lastSeenOnGround = tap.minus(min(2)))!!
        com.google.common.truth.Truth.assertThat(e.basis).isEqualTo(PositionBasis.MANUAL)
        com.google.common.truth.Truth.assertThat(e.phase).isEqualTo(FlightPhase.AIRBORNE)
        com.google.common.truth.Truth.assertThat(e.landing).isEqualTo(tap.plus(min(302)))
    }

    @org.junit.Test fun `gps fix gives real position, progress and an ETA from ground speed`() {
        val mid = dev.waypoint.core.common.geo.GreatCircle.path(per, mnl, 100)[50]
        val now = out.plus(min(200))
        val fix = GpsFix(mid, now, groundSpeedMps = 230.0, bearing = 8.0, altitudeM = 11_000.0)
        val e = PositionEstimator.estimate(per, mnl, stale, now, gps = fix)!!
        com.google.common.truth.Truth.assertThat(e.basis).isEqualTo(PositionBasis.GPS)
        com.google.common.truth.Truth.assertThat(e.phase).isEqualTo(FlightPhase.AIRBORNE)
        com.google.common.truth.Truth.assertThat(e.progress).isWithin(0.01).of(0.5)
        com.google.common.truth.Truth.assertThat(e.groundSpeedKmh!!).isWithin(0.1).of(828.0)
        // ~2,600 km to go at 828 km/h ≈ 3h08m + 5m approach slack
        val eta = java.time.Duration.between(now, e.landing).toMinutes()
        com.google.common.truth.Truth.assertThat(eta).isIn(com.google.common.collect.Range.closed(180L, 205L))
    }

    @org.junit.Test fun `stale gps fix is ignored`() {
        val now = out.plus(min(200))
        val fix = GpsFix(per, now.minus(min(10)), 230.0, null, null)
        com.google.common.truth.Truth.assertThat(PositionEstimator.estimate(per, mnl, stale, now, gps = fix)!!.basis).isEqualTo(PositionBasis.ESTIMATED)
    }

    @org.junit.Test fun `slow gps fix on the ground is taxiing, not flying`() {
        val now = out.plus(min(20))
        val fix = GpsFix(per, now, groundSpeedMps = 8.0, bearing = null, altitudeM = 20.0)
        com.google.common.truth.Truth.assertThat(PositionEstimator.estimate(per, mnl, stale, now, gps = fix)!!.phase).isEqualTo(FlightPhase.TAXIING)
    }
}
