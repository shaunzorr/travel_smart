package dev.waypoint.core.common

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.geo.GeoMath
import org.junit.Test

class GeoMathTest {
    @Test fun `perth to manila is about 5,200 km`() {
        // PER -31.9403,115.9669  MNL 14.5086,121.0194
        val km = GeoMath.greatCircleKm(-31.9403, 115.9669, 14.5086, 121.0194)
        assertThat(km).isWithin(30.0).of(5190.0)
    }

    @Test fun `same point is zero`() {
        assertThat(GeoMath.greatCircleKm(1.0, 2.0, 1.0, 2.0)).isEqualTo(0.0)
    }

    @Test fun `antipodes are half the circumference`() {
        val km = GeoMath.greatCircleKm(0.0, 0.0, 0.0, 180.0)
        assertThat(km).isWithin(0.1).of(Math.PI * GeoMath.EARTH_RADIUS_KM)
    }

    @Test fun `miles conversion`() {
        assertThat(GeoMath.kmToMiles(1.609344)).isWithin(1e-9).of(1.0)
    }
}
