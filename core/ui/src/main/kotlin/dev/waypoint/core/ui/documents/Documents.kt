package dev.waypoint.core.ui.documents

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplaneTicket
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.DocumentKind
import dev.waypoint.core.model.TravelDocument
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Shared helpers for showing documents anywhere (trip, flight). */
object DocumentIntents {
    fun authority(context: Context) = "${context.packageName}.documents"

    fun uriFor(context: Context, file: File): Uri = FileProvider.getUriForFile(context, authority(context), file)

    /** Opens in the user's viewer (PDF reader, gallery) with one-off read access. False if nothing can open it. */
    fun open(context: Context, file: File, mime: String): Boolean {
        if (!file.exists()) return false
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriFor(context, file), mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
    }

    /** Sends a copy (e.g. a boarding pass to a travel companion). The user picks where. */
    fun share(context: Context, file: File, mime: String, title: String) {
        if (!file.exists()) return
        val send = Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun call(context: Context, phone: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun copy(context: Context, label: String, text: String) {
        context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

fun DocumentKind.icon(): ImageVector = when (this) {
    DocumentKind.BOOKING -> Icons.Rounded.TaskAlt
    DocumentKind.BOARDING_PASS -> Icons.Rounded.AirplaneTicket
    DocumentKind.TICKET -> Icons.Rounded.ConfirmationNumber
    DocumentKind.RECEIPT -> Icons.Rounded.ReceiptLong
    DocumentKind.INSURANCE -> Icons.Rounded.Shield
    DocumentKind.VISA -> Icons.Rounded.Badge
    DocumentKind.ID -> Icons.Rounded.Badge
    DocumentKind.HEALTH -> Icons.Rounded.MedicalServices
    DocumentKind.ITINERARY -> Icons.Rounded.Route
    DocumentKind.OTHER -> Icons.Rounded.Description
}

/**
 * One document. Tap opens the file (or the editor when there's no file); the menu has the
 * things you need at a counter: call, copy the reference, share, edit.
 * [warnBefore]: flag an expiry before this date (e.g. the trip's last day).
 */
@Composable
fun DocumentRow(
    doc: TravelDocument,
    file: File?,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    attachedTo: String? = null,
    warnBefore: LocalDate? = null,
    /** False under a heading that already names the kind. */
    showKind: Boolean = true,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val expiring = warnBefore != null && doc.expiresBefore(warnBefore)
    val c = WaypointTheme.colors
    val open = { if (file != null && doc.file != null && DocumentIntents.open(context, file, doc.file!!.mimeType)) Unit else onEdit() }
    Row(
        modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.size(36.dp).background(c.statusInAir.copy(alpha = 0.14f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(doc.kind.icon(), contentDescription = doc.kind.label, tint = c.statusInAir, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            listOfNotNull(doc.kind.label.takeIf { showKind }, attachedTo).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(doc.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                doc.reference,
                doc.file?.let { if (it.isPdf) "PDF" else if (it.isImage) "Photo" else "File" },
                doc.expiresOn?.let { "Expires ${it.format(DATE)}" },
            ).joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(details, style = MaterialTheme.typography.bodySmall, color = if (expiring) c.statusCancelled else c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (expiring) Text("Expires before the trip ends", style = MaterialTheme.typography.bodySmall, color = c.statusCancelled)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Document options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (file != null && doc.file != null) {
                    DropdownMenuItem(text = { Text("Open") }, onClick = { menu = false; open() })
                    DropdownMenuItem(text = { Text("Share a copy") }, onClick = { menu = false; DocumentIntents.share(context, file, doc.file!!.mimeType, doc.title) })
                }
                doc.phone?.let { p -> DropdownMenuItem(text = { Text("Call $p") }, onClick = { menu = false; DocumentIntents.call(context, p) }) }
                doc.reference?.let { r -> DropdownMenuItem(text = { Text("Copy $r") }, onClick = { menu = false; DocumentIntents.copy(context, doc.title, r) }) }
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
            }
        }
    }
}

/** For the insurance shortcut: the first insurance document with a hotline. */
fun List<TravelDocument>.insuranceHotline(): TravelDocument? = firstOrNull { it.kind == DocumentKind.INSURANCE && it.phone != null }

