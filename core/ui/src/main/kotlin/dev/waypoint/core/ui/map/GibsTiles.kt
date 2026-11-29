package dev.waypoint.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class TileKey(val level: Int, val row: Int, val col: Int)

/**
 * Higher-resolution NASA Blue Marble tiles (public domain) from NASA GIBS, EPSG:4326 — the
 * same equirectangular projection as the map — cached on disk so they keep working offline.
 *
 * Tile matrix "500m": level L tiles are 512 px covering 288/2^L degrees, so level 3 equals the
 * bundled image (~8 km/px) and level 7 is ~490 m/px, the source's native resolution.
 */
object GibsTiles {
    const val BASE_LEVEL = 3
    const val MAX_LEVEL = 7
    private const val TILE_PX = 512
    private const val URL_FMT = "https://gibs.earthdata.nasa.gov/wmts/epsg4326/best/BlueMarble_ShadedRelief_Bathymetry/default/2004-08-01/500m/%d/%d/%d.jpeg"
    private const val CACHE_LIMIT_BYTES = 200L * 1024 * 1024
    private val downloads = Semaphore(4)

    fun degPerTile(level: Int) = 288.0 / (1 shl level)
    fun degPerPx(level: Int) = degPerTile(level) / TILE_PX
    private fun cols(level: Int) = ceil(360.0 / degPerTile(level)).toInt()
    private fun rows(level: Int) = ceil(180.0 / degPerTile(level)).toInt()

    /** Sharpest useful level for a screen showing [degPerScreenPx] degrees per pixel. */
    fun levelFor(degPerScreenPx: Double): Int =
        (BASE_LEVEL..MAX_LEVEL).firstOrNull { degPerPx(it) <= degPerScreenPx * 1.25 } ?: MAX_LEVEL

    /** [west, north, east, south] of a tile. */
    fun bounds(k: TileKey): DoubleArray {
        val s = degPerTile(k.level)
        return doubleArrayOf(-180 + k.col * s, 90 - k.row * s, -180 + (k.col + 1) * s, 90 - (k.row + 1) * s)
    }

    fun tilesFor(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double, level: Int): List<TileKey> {
        val s = degPerTile(level)
        val c0 = floor((minLon.coerceIn(-180.0, 180.0) + 180) / s).toInt().coerceIn(0, cols(level) - 1)
        val c1 = floor((maxLon.coerceIn(-180.0, 180.0) + 180) / s).toInt().coerceIn(0, cols(level) - 1)
        val r0 = floor((90 - maxLat.coerceIn(-90.0, 90.0)) / s).toInt().coerceIn(0, rows(level) - 1)
        val r1 = floor((90 - minLat.coerceIn(-90.0, 90.0)) / s).toInt().coerceIn(0, rows(level) - 1)
        return (r0..r1).flatMap { r -> (c0..c1).map { c -> TileKey(level, r, c) } }
    }

    private fun dir(context: Context) = File(context.filesDir, "gibs").apply { mkdirs() }
    private fun file(context: Context, k: TileKey) = File(dir(context), "${k.level}_${k.row}_${k.col}.jpg")

    /** Cached tile, else download (when [download]); null when unavailable. Never throws. */
    suspend fun load(context: Context, k: TileKey, download: Boolean = true): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = file(context, k)
        if (!f.exists() && download && !fetch(context, k)) return@withContext null
        if (!f.exists()) return@withContext null
        f.setLastModified(System.currentTimeMillis()) // LRU touch
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 })?.asImageBitmap()
    }

    private suspend fun fetch(context: Context, k: TileKey): Boolean = downloads.withPermit {
        val f = file(context, k)
        if (f.exists()) return@withPermit true
        runCatching {
            val conn = URL(URL_FMT.format(k.level, k.row, k.col)).openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "Waypoint")
            try {
                if (conn.responseCode != 200) return@runCatching false
                val tmp = File(f.path + ".part")
                conn.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                tmp.renameTo(f)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    /**
     * Downloads tiles along a route corridor so the map stays sharp offline in the air.
     * Unmetered (Wi-Fi): levels 4–7. Metered: 4–5 only (~2 MB). Then trims the cache.
     */
    suspend fun prefetchRoute(context: Context, from: LatLon, to: LatLon, corridorDeg: Double = 3.0) = withContext(Dispatchers.IO) {
        val metered = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
        val levels = if (metered) 4..5 else 4..MAX_LEVEL
        val path = GreatCircle.path(from, to, 96)
        val keys = LinkedHashSet<TileKey>()
        for (level in levels) {
            for (p in path) {
                keys += tilesFor(p.lon - corridorDeg, p.lat - corridorDeg, p.lon + corridorDeg, p.lat + corridorDeg, level)
            }
        }
        for (k in keys) if (!file(context, k).exists()) fetch(context, k)
        trim(context)
    }

    private fun trim(context: Context) {
        val files = dir(context).listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= CACHE_LIMIT_BYTES) return
        for (f in files.sortedBy { it.lastModified() }) {
            total -= f.length()
            f.delete()
            if (total <= CACHE_LIMIT_BYTES * 0.8) break
        }
    }
}
