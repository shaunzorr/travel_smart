package dev.waypoint.core.datastore

import android.app.backup.BackupManager
import android.content.Context
import androidx.core.content.edit
import java.time.Instant

/**
 * Opt-in for Android's Google backup. Plain SharedPreferences on purpose: the backup agent runs
 * in Android's restricted backup mode (no Application, no Hilt, no coroutines), so it needs a
 * synchronous read. Holds no secrets.
 */
class CloudBackupPrefs(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    val enabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, false)

    /** Last time the agent actually handed data to Google (null = never). */
    val lastBackup: Instant? get() = prefs.getLong(KEY_LAST, 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    fun setEnabled(on: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, on) }
        // Ask Android to schedule a backup pass (it runs when idle, charging and on Wi-Fi).
        BackupManager(app).dataChanged()
    }

    fun markBackedUp(at: Instant) = prefs.edit(commit = true) { putLong(KEY_LAST, at.toEpochMilli()) }

    companion object {
        const val FILE = "cloud_backup"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST = "last_backup_ms"
    }
}
