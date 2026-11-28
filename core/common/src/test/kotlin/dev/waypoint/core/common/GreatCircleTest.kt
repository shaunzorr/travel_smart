package dev.waypoint.core.common

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import org.junit.Test

class GreatCircleTest {
    private val per = LatLon(-31.94, 115.97)
    private val mnl = LatLon(14.51, 121.02)

    @Test fun `path starts and ends at the airports and stays on the circle`() {
        val p = GreatCircle.path(per, mnl, 32)
        assertThat(p).hasSize(33)
        assertThat(p.first().lat).isWithin(1e-6).of(per.lat)
        assertThat(p.last().lon).isWithin(1e-6).of(mnl.lon)
        val total = GeoMath.greatCircleKm(per.lat, per.lon, mnl.lat, mnl.lon)
        val viaMid = GeoMath.greatCircleKm(per.lat, per.lon, p[16].lat, p[16].lon) + GeoMath.greatCircleKm(p[16].lat, p[16].lon, mnl.lat, mnl.lon)
        assertThat(viaMid).isWithin(0.5).of(total)
    }

    @Test fun `northern routes bulge poleward`() {
        // London -> Los Angeles passes well north of both endpoints.
        val p = GreatCircle.path(LatLon(51.47, -0.45), LatLon(33.94, -118.41), 64)
        assertThat(p.maxOf { it.lat }).isGreaterThan(60.0)
    }

    @Test fun `pacific crossing is split at the antimeridian`() {
        val p = GreatCircle.path(LatLon(-33.95, 151.18), LatLon(33.94, -118.41), 64) // SYD -> LAX
        val parts = GreatCircle.splitAtAntimeridian(p)
        assertThat(parts).hasSize(2)
        assertThat(parts.sumOf { it.size }).isEqualTo(p.size)
    }

    @Test fun `same point`() {
        assertThat(GreatCircle.path(per, per)).hasSize(2)
    }
}
