package dev.waypoint.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import java.time.LocalDate
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding

private val LAST = java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm")

@Composable
internal fun BackupSection(vm: BackupViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var exportDialog by remember { mutableStateOf(false) }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val bytes = state.pendingExport
        if (uri == null || bytes == null) { vm.exportWritten(false); return@rememberLauncherForActivityResult }
        val ok = runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) } }.isSuccess
        vm.exportWritten(ok)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.fileForImport(runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull())
    }
    LaunchedEffect(state.pendingExport) {
        if (state.pendingExport != null) createFile.launch("waypoint-backup-${LocalDate.now()}.wpbk")
    }

    SectionCard(title = "Backup") {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Back up to Google", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (!state.googleBackup) "Off"
                    else state.lastGoogleBackup?.let { "On · last backup ${LAST.format(it.atZone(java.time.ZoneId.systemDefault()))}" } ?: "On · first backup within ~24 h",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.googleBackup) WaypointTheme.colors.statusOnTime else WaypointTheme.colors.textTertiary,
                )
            }
            androidx.compose.material3.Switch(checked = state.googleBackup, onCheckedChange = vm::setGoogleBackup)
        }
        Text(
            "Uses Android's backup to your Google account, end-to-end encrypted with your screen lock — Google can't read it, and nothing is uploaded if your phone can't encrypt it. " +
                "Runs about once a day when charging on Wi-Fi. On a new phone, choose \"restore from Google\" during setup and your flights come back. Your AeroAPI key isn't included: re-enter it.",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textSecondary,
        )
        androidx.compose.material3.HorizontalDivider(color = WaypointTheme.colors.outline, modifier = Modifier.padding(vertical = Spacing.sm))
        Text(
            "Or keep your own encrypted file (e.g. in Google Drive) — export here, restore from it on any phone. API keys aren't included.",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Button(onClick = { exportDialog = true }, enabled = !state.busy) { Text("Export") }
            OutlinedButton(onClick = { openFile.launch(arrayOf("*/*")) }, enabled = !state.busy) { Text("Restore") }
        }
        state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.accent) }
    }

    if (exportDialog) {
        PasswordDialog(
            title = "Backup password",
            confirmTwice = true,
            onDismiss = { exportDialog = false },
            onConfirm = { vm.export(it); exportDialog = false },
        )
    }
    if (state.pendingImport != null && state.decoded == null) {
        PasswordDialog(title = "Backup password", confirmTwice = false, onDismiss = vm::cancelImport, onConfirm = vm::decode)
    }
    state.decoded?.let { doc ->
        AlertDialog(
            onDismissRequest = vm::cancelImport,
            title = { Text("Restore backup?") },
            text = { Text("${doc.flights.size} flight(s) and ${doc.trips.size} trip(s). They'll be merged with what's already here; flights you already have are skipped, nothing is deleted.") },
            confirmButton = { TextButton(onClick = vm::confirmRestore) { Text("Restore") } },
            dismissButton = { TextButton(onClick = vm::cancelImport) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PasswordDialog(title: String, confirmTwice: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val valid = a.length >= 8 && (!confirmTwice || a == b)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(a, { a = it }, label = { Text("Password (8+ characters)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                if (confirmTwice) {
                    OutlinedTextField(b, { b = it }, label = { Text("Repeat password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = b.isNotEmpty() && a != b)
                    Text("There is no recovery. Lose the password, lose the backup.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.statusMinorDelay)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(a.toCharArray()) }, enabled = valid) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
