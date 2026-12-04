package dev.waypoint.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/**
 * Phone photos are 12+ MP; Claude reads text fine at ~1600 px on the long side, and every pixel
 * beyond that is paid input. Shrinks large images to JPEG; small ones pass through untouched.
 */
object ImagePrep {
    const val MAX_SIDE = 1600
    private val ACCEPTED = setOf("image/jpeg", "image/png", "image/gif", "image/webp")

    fun forClaude(bytes: ByteArray, mimeType: String, name: String): ImportPart.File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        // Claude takes JPEG, PNG, GIF and WebP only: anything else (HEIC from many phone cameras) is re-encoded.
        val accepted = mimeType in ACCEPTED
        if (accepted && longest <= MAX_SIDE && bytes.size < 3_500_000) return ImportPart.File(bytes, mimeType, name)
        var sample = 1
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return ImportPart.File(bytes, mimeType, name)
        val scale = MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true) else decoded
        val out = ByteArrayOutputStream()
        sized.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return ImportPart.File(out.toByteArray(), "image/jpeg", name)
    }
}
