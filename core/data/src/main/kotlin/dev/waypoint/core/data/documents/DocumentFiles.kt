package dev.waypoint.core.data.documents

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.model.StoredFile
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Document files, copied into app-private storage (`files/documents`). Private storage is
 * covered by Android's file-based encryption and invisible to other apps; files are shared out
 * only through a FileProvider when you open one. Copies, never references: the original can be
 * deleted from Downloads or the email app and the document stays here.
 */
@Singleton
class DocumentFiles @Inject constructor(@ApplicationContext private val context: Context) {
    val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(name: String): File = File(dir, name)

    /** Copies [uri] (from the file picker) in. Fails above [MAX_BYTES] rather than filling the phone. */
    suspend fun import(uri: Uri): Result<StoredFile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var display = "document"
            var size = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { display = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
            require(size <= MAX_BYTES) { "That file is over ${MAX_BYTES / 1_000_000} MB" }
            val mime = resolver.getType(uri) ?: guessMime(display)
            val name = UUID.randomUUID().toString() + extension(display, mime)
            val target = file(name)
            resolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Couldn't read that file" }
                target.outputStream().use { out ->
                    val copied = input.copyTo(out)
                    if (copied > MAX_BYTES) { target.delete(); error("That file is over ${MAX_BYTES / 1_000_000} MB") }
                }
            }
            StoredFile(name, display, mime, target.length())
        }
    }

    /** A new empty file for the camera to write into; becomes a document via [adoptPhoto]. */
    fun newPhotoTarget(): File = file("${UUID.randomUUID()}.jpg")

    fun adoptPhoto(f: File, label: String): StoredFile? =
        f.takeIf { it.exists() && it.length() > 0 }?.let { StoredFile(it.name, "$label.jpg", "image/jpeg", it.length()) }

    suspend fun delete(name: String) = withContext(Dispatchers.IO) { file(name).delete() }

    /**
     * Deletes files no document references (left behind by cascade deletes or an abandoned
     * form). Files newer than [GRACE_MS] are kept: they may belong to a form still being filled in.
     */
    suspend fun sweep(referenced: Set<String>) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - GRACE_MS
        dir.listFiles()?.filter { it.name !in referenced && it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    fun totalBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0

    private fun guessMime(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    private fun extension(name: String, mime: String): String {
        val fromName = name.substringAfterLast('.', "").lowercase().takeIf { it.length in 1..5 }
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        return (fromName ?: fromMime)?.let { ".$it" } ?: ""
    }

    companion object {
        const val DIR = "documents"
        const val MAX_BYTES = 50_000_000L
        private const val GRACE_MS = 6 * 60 * 60 * 1000L
    }
}
