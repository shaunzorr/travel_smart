package dev.waypoint.core.common.geo

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

object GreatCircle {
    /** [segments]+1 points along the shortest path (spherical slerp). */
    fun path(a: LatLon, b: LatLon, segments: Int = 64): List<LatLon> {
        val p1 = toVec(a)
        val p2 = toVec(b)
        val dot = (p1[0] * p2[0] + p1[1] * p2[1] + p1[2] * p2[2]).coerceIn(-1.0, 1.0)
        val omega = acos(dot)
        if (omega < 1e-6) return listOf(a, b) // < ~6 m apart (acos is imprecise near 1)
        val s = sin(omega)
        return (0..segments).map { i ->
            val t = i.toDouble() / segments
            val k1 = sin((1 - t) * omega) / s
            val k2 = sin(t * omega) / s
            fromVec(doubleArrayOf(k1 * p1[0] + k2 * p2[0], k1 * p1[1] + k2 * p2[1], k1 * p1[2] + k2 * p2[2]))
        }
    }

    /**
     * Splits a path where it crosses the ±180° meridian so a flat map doesn't draw a line
     * across the whole world (e.g. Sydney → Los Angeles).
     */
    fun splitAtAntimeridian(path: List<LatLon>): List<List<LatLon>> {
        val out = mutableListOf(mutableListOf<LatLon>())
        for (p in path) {
            val last = out.last().lastOrNull()
            if (last != null && abs(p.lon - last.lon) > 180) out += mutableListOf<LatLon>()
            out.last() += p
        }
        return out.filter { it.size > 1 }
    }

    private fun toVec(p: LatLon): DoubleArray {
        val lat = Math.toRadians(p.lat)
        val lon = Math.toRadians(p.lon)
        return doubleArrayOf(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat))
    }

    private fun fromVec(v: DoubleArray): LatLon {
        val n = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        return LatLon(Math.toDegrees(asin(v[2] / n)), Math.toDegrees(atan2(v[1], v[0])))
    }
}
