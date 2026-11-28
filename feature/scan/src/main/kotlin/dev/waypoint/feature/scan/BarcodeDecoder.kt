package dev.waypoint.feature.scan

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Boarding passes use PDF417 (paper/most apps), Aztec (many mobile passes) or QR. */
internal object BarcodeDecoder {
    val options: BarcodeScannerOptions = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_PDF417, Barcode.FORMAT_AZTEC, Barcode.FORMAT_QR_CODE, Barcode.FORMAT_DATA_MATRIX)
        .build()

    fun client(): BarcodeScanner = BarcodeScanning.getClient(options)

    /** Decodes a gallery image / screenshot. Returns every raw value found. */
    suspend fun fromImage(context: Context, uri: Uri): Result<List<String>> = runCatching {
        val image = InputImage.fromFilePath(context, uri)
        val scanner = client()
        try {
            suspendCancellableCoroutine { cont ->
                scanner.process(image)
                    .addOnSuccessListener { codes -> cont.resume(codes.mapNotNull { it.rawValue }) }
                    .addOnFailureListener { e -> cont.resume(emptyList()).also { android.util.Log.w("Scan", "decode failed", e) } }
            }
        } finally {
            scanner.close()
        }
    }
}
