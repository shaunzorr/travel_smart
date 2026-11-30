package dev.waypoint.feature.trips.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import dev.waypoint.core.data.repository.TripOverview
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.TravelDocument
import dev.waypoint.core.ui.documents.DocumentRow

/**
 * Every document for the trip, including those on its flights, stays and plans, grouped by
 * kind. Anything that expires before the trip ends is flagged.
 */
internal fun LazyListScope.documentsTab(o: TripOverview, state: TripDetailUiState, fileFor: (TravelDocument) -> java.io.File?, onEdit: (Long) -> Unit, onAdd: () -> Unit) {
    item("docs-add") {
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.End) {
            Button(onClick = onAdd) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.padding(start = Spacing.xs)); Text("Add document") }
        }
    }
    if (state.documents.isEmpty()) {
        item("docs-empty") {
            SectionCard {
                Text("Keep everything for this trip in one place", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Booking confirmations, boarding passes, tickets, receipts, travel insurance (with its emergency number), visas and copies of your passport. " +
                        "PDFs and photos are stored privately on this phone and open offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaypointTheme.colors.textSecondary,
                )
            }
        }
        return
    }
    val tripEnd = o.summary.end
    state.documents.groupBy { it.doc.kind }.forEach { (kind, items) ->
        item("docs-${kind.name}") {
            SectionCard(title = kind.label + if (items.size > 1) " (${items.size})" else "") {
                items.forEachIndexed { i, it ->
                    if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
                    DocumentRow(it.doc, fileFor(it.doc), onEdit = { onEdit(it.doc.id) }, attachedTo = it.attachedTo, warnBefore = tripEnd, showKind = false)
                }
            }
        }
    }
}
