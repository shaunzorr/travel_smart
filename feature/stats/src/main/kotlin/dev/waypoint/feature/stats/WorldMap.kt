package dev.waypoint.feature.stats

import android.content.Context
import java.io.DataInputStream

/** Natural Earth 1:110m land rings from assets (see tools/reference/build_world_map.py). */
internal object WorldMap {
    @Volatile private var cache: List<FloatArray>? = null

    /** Each ring is [lon0, lat0, lon1, lat1, …] in degrees. */
    fun rings(context: Context): List<FloatArray> = cache ?: synchronized(this) {
        cache ?: load(context).also { cache = it }
    }

    private fun load(context: Context): List<FloatArray> = DataInputStream(context.assets.open("world_110m.bin").buffered()).use { inp ->
        List(inp.readInt()) {
            val n = inp.readInt()
            FloatArray(n * 2) { inp.readShort() / 100f }
        }
    }
}
