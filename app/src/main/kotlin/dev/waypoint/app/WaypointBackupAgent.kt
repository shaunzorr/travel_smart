package dev.waypoint.app

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.database.sqlite.SQLiteDatabase
import android.os.ParcelFileDescriptor
import dev.waypoint.core.datastore.CloudBackupPrefs
import java.time.Instant

/**
 * Gate in front of Android Auto Backup. Nothing is backed up unless the user opted in
 * (Settings → Backup). What gets included is defined in res/xml/backup_rules.xml and
 * data_extraction_rules.xml; cloud backups additionally require client-side (end-to-end)
 * encryption, so Google only ever stores data it can't read.
 *
 * Runs in Android's restricted backup mode: no Application subclass, no Hilt.
 */
class WaypointBackupAgent : BackupAgent() {

    override fun onFullBackup(data: FullBackupDataOutput) {
        val prefs = CloudBackupPrefs(this)
        if (!prefs.enabled) return // opted out: back up nothing
        checkpoint()
        super.onFullBackup(data)
        prefs.markBackedUp(Instant.now())
    }

    /**
     * Room uses write-ahead logging; flush the log into the main file so the backed-up copy is
     * complete on its own. Best-effort: a busy or missing database just backs up as-is.
     */
    private fun checkpoint() {
        val file = getDatabasePath(USER_DB)
        if (!file.exists()) return
        runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            }
        }
    }

    // Key/value backup isn't used (fullBackupOnly=true); required overrides.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    private companion object {
        const val USER_DB = "waypoint.db" // WaypointDatabase.NAME
    }
}
