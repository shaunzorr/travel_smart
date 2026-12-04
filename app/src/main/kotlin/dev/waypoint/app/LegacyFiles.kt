package dev.waypoint.app

import android.content.Context
import java.io.File

/**
 * Files left by removed features. The document store (builds 21–23) kept PDFs and photos in
 * `files/documents`; its database tables are dropped by migration 6 → 7, so the files are
 * unreachable. Safe to run on every start: a no-op once the folder is gone.
 */
internal object LegacyFiles {
    fun clean(context: Context) {
        File(context.filesDir, "documents").takeIf { it.exists() }?.deleteRecursively()
    }
}
