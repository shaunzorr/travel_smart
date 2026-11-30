package dev.waypoint.feature.trips.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.TravelDocument
import dev.waypoint.core.ui.rememberTimeDisplay
import dev.waypoint.feature.trips.DocumentEditDestination
import dev.waypoint.feature.trips.TripsNavigator
import dev.waypoint.feature.trips.components.FlightPickerSheet

@Composable
internal fun TripDetailRoute(nav: TripsNavigator, vm: TripDetailViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    val tripId = state.overview?.id ?: 0L
    TripDetailScreen(
        state = state,
        handlers = TripDetailHandlers(
            back = nav.back,
            rename = vm::rename,
            delete = vm::delete,
            addFlights = vm::addFlights,
            itinerary = ItineraryActions(
                openFlight = nav.openFlight,
                removeFlight = vm::removeFlight,
                editStay = { nav.editStay(tripId, it) },
                editPlan = { nav.editPlan(tripId, it) },
                addFlights = {},
            ),
            editDocument = { nav.editDocument(DocumentEditDestination(tripId = tripId, documentId = it)) },
            fileFor = vm::fileFor,
            packing = PackingActions(
                add = { vm.addItems(listOf(it to "")) },
                template = vm::applyTemplate,
                check = vm::setChecked,
                delete = vm::deleteItem,
                clearChecked = vm::clearChecked,
                uncheckAll = vm::uncheckAll,
            ),
        ),
    )
}

internal class TripDetailHandlers(
    val back: () -> Unit,
    val rename: (String) -> Unit,
    val delete: () -> Unit,
    val addFlights: (List<Long>) -> Unit,
    val itinerary: ItineraryActions,
    val editDocument: (Long) -> Unit,
    val fileFor: (TravelDocument) -> java.io.File?,
    val packing: PackingActions,
)

private enum class TripTab(val label: String) { ITINERARY("Itinerary"), DOCUMENTS("Documents"), PACKING("Packing") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripDetailScreen(state: TripDetailUiState, handlers: TripDetailHandlers, initialTab: Int = 0) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val o = state.overview
    val times = rememberTimeDisplay(state.use24Hour, state.homeZone)
    val itinerary = ItineraryActions(
        openFlight = handlers.itinerary.openFlight,
        removeFlight = handlers.itinerary.removeFlight,
        editStay = handlers.itinerary.editStay,
        editPlan = handlers.itinerary.editPlan,
        addFlights = { adding = true },
    )

    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(o?.name ?: "Trip", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = handlers.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    actions = {
                        if (o != null) {
                            IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Rename trip") }
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Add flights") }, onClick = { menu = false; adding = true })
                                DropdownMenuItem(text = { Text("Add stay") }, onClick = { menu = false; itinerary.editStay(0) })
                                DropdownMenuItem(text = { Text("Add plan") }, onClick = { menu = false; itinerary.editPlan(0) })
                                DropdownMenuItem(text = { Text("Add document") }, onClick = { menu = false; handlers.editDocument(0) })
                                DropdownMenuItem(text = { Text("Delete trip") }, onClick = { menu = false; confirmDelete = true })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
                )
                PrimaryTabRow(selectedTabIndex = tab, containerColor = WaypointTheme.colors.background) {
                    TripTab.entries.forEachIndexed { i, t ->
                        val badge = when (t) {
                            TripTab.DOCUMENTS -> state.documents.size.takeIf { it > 0 }?.let { " ($it)" }
                            TripTab.PACKING -> state.checklist.takeIf { it.isNotEmpty() }?.let { l -> " ${l.count { it.done }}/${l.size}" }
                            else -> null
                        }.orEmpty()
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t.label + badge, maxLines = 1) })
                    }
                }
            }
        },
    ) { padding ->
        if (o == null) return@Scaffold
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, top = Spacing.md, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            when (TripTab.entries[tab]) {
                TripTab.ITINERARY -> itineraryTab(o, state, times, itinerary)
                TripTab.DOCUMENTS -> documentsTab(o, state, handlers.fileFor, handlers.editDocument) { handlers.editDocument(0) }
                TripTab.PACKING -> packingTab(state.checklist, handlers.packing)
            }
        }
    }

    if (renaming && o != null) RenameDialog(o.name, onDismiss = { renaming = false }) { handlers.rename(it); renaming = false }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete trip?") },
            text = { Text("The trip, its stays, plans, documents and packing list are removed. Its flights (and their documents) stay in Waypoint, just ungrouped.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; handlers.delete() }) { Text("Delete", color = WaypointTheme.colors.statusCancelled) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (adding) {
        FlightPickerSheet(
            title = "Add flights to ${o?.name ?: "trip"}",
            choices = state.choices,
            askName = false,
            confirmLabel = "Add",
            onDismiss = { adding = false },
            onConfirm = { _, ids -> handlers.addFlights(ids); adding = false },
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename trip") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Trip name") }) },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

