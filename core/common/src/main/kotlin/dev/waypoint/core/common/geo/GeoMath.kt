package dev.waypoint.core.common.geo

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    /** IUGG mean Earth radius. */
    const val EARTH_RADIUS_KM = 6371.0088
    const val KM_PER_MILE = 1.609344

    /** Great-circle distance via haversine (accurate to ~0.5% vs WGS-84 geodesic). */
    fun greatCircleKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun kmToMiles(km: Double): Double = km / KM_PER_MILE
}
