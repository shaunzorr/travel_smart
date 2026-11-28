package dev.waypoint.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build

/**
 * NASA Blue Marble (public domain) as one equirectangular JPEG in assets
 * (tools/reference/build_satellite.py). Only the visible region is decoded, sub-sampled to roughly
 * the screen resolution, so memory stays small even though the full image is 5120×2560.
 */
object SatelliteImagery {
    const val WIDTH = 5120
    const val HEIGHT = 2560
    private const val ASSET = "world_satellite.jpg"

    @Volatile private var decoder: BitmapRegionDecoder? = null

    private fun decoder(context: Context): BitmapRegionDecoder = decoder ?: synchronized(this) {
        decoder ?: context.assets.open(ASSET).use { stream ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BitmapRegionDecoder.newInstance(stream)!!
            else @Suppress("DEPRECATION") BitmapRegionDecoder.newInstance(stream, false)!!
        }.also { decoder = it }
    }

    /** Pixel x/y in the full image for a longitude/latitude. */
    fun px(lon: Double) = ((lon + 180.0) / 360.0 * WIDTH)
    fun py(lat: Double) = ((90.0 - lat) / 180.0 * HEIGHT)

    /**
     * Decodes the bounding box [minLon, minLat, maxLon, maxLat] (clamped to the world) at about
     * [targetWidthPx] pixels wide. Returns the bitmap plus the actual box it covers.
     */
    fun decode(context: Context, minLon: Double, minLat: Double, maxLon: Double, maxLat: Double, targetWidthPx: Int): Pair<Bitmap, DoubleArray>? {
        val l = px(minLon.coerceIn(-180.0, 180.0)).toInt().coerceIn(0, WIDTH - 1)
        val r = px(maxLon.coerceIn(-180.0, 180.0)).toInt().coerceIn(l + 1, WIDTH)
        val t = py(maxLat.coerceIn(-90.0, 90.0)).toInt().coerceIn(0, HEIGHT - 1)
        val b = py(minLat.coerceIn(-90.0, 90.0)).toInt().coerceIn(t + 1, HEIGHT)
        var sample = 1
        while ((r - l) / (sample * 2) >= targetWidthPx) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bmp = runCatching { decoder(context).decodeRegion(Rect(l, t, r, b), opts) }.getOrNull() ?: return null
        val box = doubleArrayOf(
            l / WIDTH.toDouble() * 360 - 180,
            90 - b / HEIGHT.toDouble() * 180,
            r / WIDTH.toDouble() * 360 - 180,
            90 - t / HEIGHT.toDouble() * 180,
        )
        return bmp to box
    }
}
