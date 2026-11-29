package dev.waypoint.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.backup.BackupCodec
import dev.waypoint.core.data.backup.BackupCodec.DecodeResult
import dev.waypoint.core.data.backup.BackupDocument
import dev.waypoint.core.data.backup.BackupRepository
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BackupUiState(
    val busy: Boolean = false,
    val message: String? = null,
    /** Export: encrypted bytes waiting for the user to pick a destination file. */
    val pendingExport: ByteArray? = null,
    /** Import: raw file bytes waiting for a password. */
    val pendingImport: ByteArray? = null,
    /** Import: decoded and ready, awaiting the user's go-ahead. */
    val decoded: BackupDocument? = null,
    val googleBackup: Boolean = false,
    val lastGoogleBackup: java.time.Instant? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val repo: BackupRepository,
    private val settings: dev.waypoint.core.data.repository.SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState(googleBackup = settings.cloudBackupEnabled, lastGoogleBackup = settings.lastCloudBackup))

    fun setGoogleBackup(on: Boolean) {
        settings.setCloudBackup(on)
        _state.update { it.copy(googleBackup = on) }
    }
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    fun export(password: CharArray) = viewModelScope.launch {
        if (password.size < BackupCodec.MIN_PASSWORD) {
            _state.update { it.copy(message = "Use at least ${BackupCodec.MIN_PASSWORD} characters") }
            return@launch
        }
        _state.update { it.copy(busy = true, message = null) }
        // PBKDF2 at 210k iterations takes ~0.5 s on a phone; keep it off the main thread.
        val bytes = withContext(Dispatchers.Default) { runCatching { repo.export(password) } }
        password.fill(' ')
        _state.update { s ->
            bytes.fold(
                onSuccess = { s.copy(busy = false, pendingExport = it) },
                onFailure = { e -> s.copy(busy = false, message = "Export failed: ${e.message}") },
            )
        }
    }

    fun exportWritten(ok: Boolean) = _state.update {
        it.copy(pendingExport = null, message = if (ok) "Backup saved. Keep the password safe — it can't be recovered." else "Backup not saved")
    }

    fun fileForImport(bytes: ByteArray?) = _state.update {
        if (bytes == null) it.copy(message = "Couldn't read that file") else it.copy(pendingImport = bytes, message = null)
    }

    fun decode(password: CharArray) = viewModelScope.launch {
        val bytes = _state.value.pendingImport ?: return@launch
        _state.update { it.copy(busy = true, message = null) }
        val r = withContext(Dispatchers.Default) { repo.decode(bytes, password) }
        password.fill(' ')
        _state.update {
            when (r) {
                is DecodeResult.Ok -> it.copy(busy = false, decoded = r.document)
                DecodeResult.WrongPasswordOrCorrupt -> it.copy(busy = false, message = "Wrong password, or the file is damaged")
                DecodeResult.NotABackup -> it.copy(busy = false, pendingImport = null, message = "That isn't a Waypoint backup")
                is DecodeResult.UnsupportedVersion -> it.copy(busy = false, pendingImport = null, message = "Backup from a newer app version (${r.version}). Update Waypoint first.")
            }
        }
    }

    fun confirmRestore() = viewModelScope.launch {
        val doc = _state.value.decoded ?: return@launch
        _state.update { it.copy(busy = true) }
        val s = runCatching { repo.restore(doc) }
        _state.update {
            BackupUiState(
                message = s.fold(
                    { r -> "Restored ${r.added} flight(s)" + (if (r.stays > 0) " and ${r.stays} stay(s)" else "") + if (r.skippedDuplicates > 0) ", skipped ${r.skippedDuplicates} already here" else "" },
                    { e -> "Restore failed: ${e.message}" },
                ),
            )
        }
    }

    fun cancelImport() = _state.update { it.copy(pendingImport = null, decoded = null) }
    fun messageShown() = _state.update { it.copy(message = null) }
}
