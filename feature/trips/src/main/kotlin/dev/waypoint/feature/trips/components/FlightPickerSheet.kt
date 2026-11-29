package dev.waypoint.feature.trips.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.TripSummaries
import java.time.format.DateTimeFormatter

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Pick flights for a trip. With [askName] it's the "new trip" flow: the name is suggested from the
 * selection until the user types their own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FlightPickerSheet(
    title: String,
    choices: List<FlightChoice>,
    askName: Boolean,
    confirmLabel: String,
    /** New trips can start with no flights (e.g. only stays so far). */
    allowEmpty: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (name: String, flightIds: List<Long>) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var typedName by rememberSaveable { mutableStateOf<String?>(null) }
    val suggested = remember(selected, choices) {
        TripSummaries.suggestName(choices.filter { it.id in selected }.map { it.item.flight })
    }
    val name = typedName ?: if (selected.isEmpty()) "" else suggested

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = WaypointTheme.colors.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter).navigationBarsPadding()) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (askName) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { typedName = it },
                    label = { Text("Trip name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
                )
            }
            if (choices.isEmpty()) {
                Text(
                    if (allowEmpty) "No flights yet. Name the trip and add stays or flights later." else "No other flights to add. Add a flight first, then group it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaypointTheme.colors.textSecondary,
                    modifier = Modifier.padding(vertical = Spacing.lg),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(top = Spacing.sm)) {
                val firstPast = choices.indexOfFirst { !it.upcoming }
                choices.forEachIndexed { i, c ->
                    if (i == 0 && c.upcoming) item("h-up") { Overline("Upcoming", Modifier.padding(vertical = Spacing.sm)) }
                    if (i == firstPast) item("h-past") { Overline("Past", Modifier.padding(vertical = Spacing.sm)) }
                    item(c.id) {
                        ChoiceRow(c, checked = c.id in selected) {
                            selected = if (c.id in selected) selected - c.id else selected + c.id
                        }
                    }
                }
            }
            Button(
                onClick = { onConfirm(name, selected) },
                enabled = (selected.isNotEmpty() || allowEmpty) && (!askName || name.isNotBlank()),
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
            ) { Text(if (selected.isEmpty()) confirmLabel else "$confirmLabel (${selected.size})") }
        }
    }
}

@Composable
private fun ChoiceRow(c: FlightChoice, checked: Boolean, onToggle: () -> Unit) {
    val f = c.item.flight
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text("${f.origin.code} → ${f.destination.code}  ·  ${f.label}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(f.localDepartureDate.format(DATE), "${f.origin.displayCity} → ${f.destination.displayCity}").joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            c.currentTrip?.let {
                Text("Moves from “$it”", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.statusMinorDelay)
            }
        }
    }
}
