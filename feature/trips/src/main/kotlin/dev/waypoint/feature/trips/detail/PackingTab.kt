package dev.waypoint.feature.trips.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.PackingTemplate
import dev.waypoint.core.model.ChecklistItem

internal class PackingActions(
    val add: (String) -> Unit,
    val template: (PackingTemplate) -> Unit,
    val check: (Long, Boolean) -> Unit,
    val delete: (Long) -> Unit,
    val clearChecked: () -> Unit,
    val uncheckAll: () -> Unit,
)

/** Packing and to-do list: sections from templates, your own lines under "Added". */
internal fun LazyListScope.packingTab(items: List<ChecklistItem>, actions: PackingActions) {
    item("pack-head") { PackingHeader(items, actions) }
    items.groupBy { it.section.ifBlank { "Added" } }.forEach { (section, lines) ->
        item("pack-$section") {
            SectionCard(title = "$section · ${lines.count { it.done }}/${lines.size}") {
                lines.forEach { line -> PackingLine(line, actions) }
            }
        }
    }
    item("pack-templates") { Templates(items.isEmpty(), actions) }
}

@Composable
private fun PackingHeader(items: List<ChecklistItem>, actions: PackingActions) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit = { if (text.isNotBlank()) { actions.add(text); text = "" } }
    SectionCard {
        if (items.isNotEmpty()) {
            val done = items.count { it.done }
            Text("$done of ${items.size} packed", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(
                progress = { done / items.size.toFloat() },
                color = WaypointTheme.colors.statusOnTime,
                trackColor = WaypointTheme.colors.outline,
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Add something to pack or do") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = { TextButton(onClick = submit, enabled = text.isNotBlank()) { Text("Add") } },
            modifier = Modifier.fillMaxWidth(),
        )
        if (items.any { it.done }) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = actions.uncheckAll) { Text("Untick all (for the trip home)") }
                TextButton(onClick = actions.clearChecked) { Text("Remove ticked") }
            }
        }
    }
}

@Composable
private fun PackingLine(line: ChecklistItem, actions: PackingActions) {
    Row(Modifier.fillMaxWidth().clickable { actions.check(line.id, !line.done) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = line.done, onCheckedChange = { actions.check(line.id, it) })
        Text(
            line.text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (line.done) WaypointTheme.colors.textTertiary else WaypointTheme.colors.textPrimary,
            textDecoration = if (line.done) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { actions.delete(line.id) }) { Icon(Icons.Rounded.Close, contentDescription = "Remove ${line.text}", tint = WaypointTheme.colors.textTertiary) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Templates(empty: Boolean, actions: PackingActions) {
    SectionCard {
        Overline(if (empty) "Start from a list" else "Add more from a list")
        Text("Adds what's missing; nothing you already have is duplicated.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PackingTemplate.entries.forEach { t -> AssistChip(onClick = { actions.template(t) }, label = { Text(t.label) }) }
        }
    }
}
