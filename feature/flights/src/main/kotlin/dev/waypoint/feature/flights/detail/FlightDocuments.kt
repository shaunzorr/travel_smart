package dev.waypoint.feature.flights.detail

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.TravelDocument
import dev.waypoint.core.ui.documents.DocumentRow

/** Places the flight screen links out to; the app decides where they go. */
class FlightDetailLinks(
    val openTrip: (Long) -> Unit,
    val addDocument: (flightId: Long) -> Unit,
    val editDocument: (documentId: Long) -> Unit,
)

/** Boarding pass, e-ticket, receipt: kept on the flight, open offline at the gate. */
@Composable
internal fun FlightDocumentsCard(state: FlightDetailUiState, flightId: Long, links: FlightDetailLinks, fileFor: (TravelDocument) -> java.io.File?) {
    SectionCard(title = "Documents") {
        if (state.documents.isEmpty()) {
            Text("Keep the boarding pass, e-ticket or receipt here; it opens offline.", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
        }
        state.documents.forEachIndexed { i, d ->
            if (i > 0) HorizontalDivider(color = WaypointTheme.colors.outline)
            DocumentRow(d, fileFor(d), onEdit = { links.editDocument(d.id) })
        }
        TextButton(onClick = { links.addDocument(flightId) }) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.padding(start = Spacing.xs))
            Text("Add document")
        }
    }
}
