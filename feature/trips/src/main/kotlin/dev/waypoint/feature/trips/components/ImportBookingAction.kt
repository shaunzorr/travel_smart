package dev.waypoint.feature.trips.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Top-bar action to import a booking from inside the app (the same reader as sharing to
 * Waypoint): pick PDFs/screenshots, or paste the text of a confirmation email.
 */
@Composable
internal fun ImportBookingAction(onImport: (uris: List<String>, text: String?) -> Unit) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImport(uris.map { it.toString() }, null)
    }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.AutoAwesome, contentDescription = "Import a booking") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Import from PDF or screenshot") }, onClick = { menu = false; pick.launch(arrayOf("application/pdf", "image/*")) })
            DropdownMenuItem(text = { Text("Import from pasted text") }, onClick = { menu = false; pasting = true })
        }
    }
    if (pasting) {
        var text by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pasting = false },
            title = { Text("Paste a confirmation") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Email or booking text") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                )
            },
            confirmButton = { TextButton(onClick = { pasting = false; onImport(emptyList(), text) }, enabled = text.isNotBlank()) { Text("Read it") } },
            dismissButton = { TextButton(onClick = { pasting = false }) { Text("Cancel") } },
        )
    }
}
