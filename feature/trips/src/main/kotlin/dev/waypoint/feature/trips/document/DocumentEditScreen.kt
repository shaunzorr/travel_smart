package dev.waypoint.feature.trips.document

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.DocumentKind
import dev.waypoint.core.ui.documents.DocumentIntents
import dev.waypoint.feature.trips.components.DatePickDialog
import dev.waypoint.feature.trips.components.FORM_DATE
import java.util.Locale

@Composable
internal fun DocumentEditRoute(onDone: () -> Unit, vm: DocumentEditViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importFile) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), vm::photoTaken)
    val launchCamera = { takePhoto.launch(DocumentIntents.uriFor(context, vm.photoTarget())) }
    // The app declares CAMERA (for the boarding-pass scanner), so Android requires it for the camera app too.
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) launchCamera() }
    DocumentEditScreen(
        state = state,
        onBack = onDone,
        onEdit = vm::edit,
        onPickFile = { pick.launch(arrayOf("application/pdf", "image/*", "*/*")) },
        onTakePhoto = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera()
            else cameraPermission.launch(Manifest.permission.CAMERA)
        },
        onOpenFile = { state.form.file?.let { f -> DocumentIntents.open(context, vm.fileFor(f), f.mimeType) } },
        onRemoveFile = vm::removeFile,
        onSave = vm::save,
        onDelete = vm::delete,
        onMessageShown = vm::messageShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DocumentEditScreen(
    state: DocumentEditUiState,
    onBack: () -> Unit,
    onEdit: ((DocumentForm) -> DocumentForm) -> Unit,
    onPickFile: () -> Unit,
    onTakePhoto: () -> Unit,
    onOpenFile: () -> Unit,
    onRemoveFile: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val f = state.form
    var pickExpiry by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); onMessageShown() } }
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "Add document" else "Edit document") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { if (!state.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete document") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                DocumentKind.entries.forEach { k -> FilterChip(selected = f.kind == k, onClick = { onEdit { it.copy(kind = k) } }, label = { Text(k.label) }) }
            }
            FileCard(state, onPickFile, onTakePhoto, onOpenFile, onRemoveFile)
            OutlinedTextField(
                f.title, { v -> onEdit { it.copy(title = v) } }, label = { Text("Title") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth(),
            )
            TargetPicker(f.target, state.targets) { t -> onEdit { it.copy(target = t) } }
            OutlinedTextField(
                f.reference, { v -> onEdit { it.copy(reference = v) } }, label = { Text(referenceLabel(f.kind)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                f.phone, { v -> onEdit { it.copy(phone = v) } }, label = { Text(if (f.kind == DocumentKind.INSURANCE) "Emergency assistance line" else "Phone") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
            )
            Column {
                Overline("Valid until (optional)")
                OutlinedButton(onClick = { pickExpiry = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(f.expiresOn?.format(FORM_DATE) ?: "No expiry", color = if (f.expiresOn == null) WaypointTheme.colors.textTertiary else androidx.compose.ui.graphics.Color.Unspecified)
                }
            }
            OutlinedTextField(f.notes, { v -> onEdit { it.copy(notes = v) } }, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Button(onClick = onSave, enabled = f.canSave && !state.importing, modifier = Modifier.fillMaxWidth()) { Text(if (state.isNew) "Save document" else "Save") }
            Text(
                "Files are copied into Waypoint's private storage on this phone, so they stay available offline even if you delete the original. " +
                    "They move with a phone-to-phone transfer but aren't in Google backup or the encrypted export (too large).",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }
    if (pickExpiry) DatePickDialog(f.expiresOn, { pickExpiry = false }, { d -> onEdit { it.copy(expiresOn = d) } }, onClear = { onEdit { it.copy(expiresOn = null) } })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete document?") },
            text = { Text("“${f.title}” and its file are removed from this phone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = WaypointTheme.colors.statusCancelled) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FileCard(state: DocumentEditUiState, onPick: () -> Unit, onPhoto: () -> Unit, onOpen: () -> Unit, onRemove: () -> Unit) {
    val file = state.form.file
    SectionCard(title = "File") {
        when {
            state.importing -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Copying…", style = MaterialTheme.typography.bodyMedium)
            }
            file != null -> {
                Text(file.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sizeText(file.sizeBytes) + " · " + (if (file.isPdf) "PDF" else if (file.isImage) "Image" else file.mimeType), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton(onClick = onOpen) { Text("Open") }
                    TextButton(onClick = onPick) { Text("Replace") }
                    TextButton(onClick = onRemove) { Text("Remove", color = WaypointTheme.colors.statusCancelled) }
                }
            }
            else -> {
                Text("Optional: a PDF, screenshot or photo of the booking, receipt or policy.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
                Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedButton(onClick = onPick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AttachFile, null, Modifier.size(18.dp)); Spacer(Modifier.padding(start = Spacing.xs)); Text("Choose file")
                    }
                    OutlinedButton(onClick = onPhoto, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.padding(start = Spacing.xs)); Text("Take photo")
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetPicker(selected: AttachTarget?, targets: List<AttachTarget>, onPick: (AttachTarget) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Overline("Belongs to")
        Box {
            OutlinedButton(onClick = { open = true }, enabled = targets.size > 1, modifier = Modifier.fillMaxWidth()) {
                Text(selected?.label ?: "Choose", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                targets.forEach { t -> DropdownMenuItem(text = { Text(t.label) }, onClick = { onPick(t); open = false }) }
            }
        }
    }
}

private fun referenceLabel(kind: DocumentKind) = when (kind) {
    DocumentKind.INSURANCE -> "Policy number"
    DocumentKind.VISA -> "Visa / application number"
    DocumentKind.ID -> "Document number"
    DocumentKind.RECEIPT -> "Invoice / order number"
    DocumentKind.TICKET, DocumentKind.BOARDING_PASS -> "Ticket / record locator"
    else -> "Reference / booking number"
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> "${bytes / 1_000} KB"
    else -> "$bytes B"
}
