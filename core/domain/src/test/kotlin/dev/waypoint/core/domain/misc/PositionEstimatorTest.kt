package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.domain.position.FlightPhase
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
        assertThat(e.basedOnActuals).isFalse() // landing still assumed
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
