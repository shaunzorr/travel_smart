package dev.waypoint.feature.trips.detail

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.data.repository.TripOverview
import dev.waypoint.core.designsystem.component.InfoTile
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.domain.trips.TimelineEntry
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.core.domain.trips.TripTimeline
import dev.waypoint.core.ui.TimeDisplay
import dev.waypoint.core.ui.documents.DocumentIntents
import dev.waypoint.core.ui.documents.insuranceHotline
import dev.waypoint.core.ui.map.FlightMap
import dev.waypoint.feature.trips.components.GapRow
import dev.waypoint.feature.trips.components.LegRow
import dev.waypoint.feature.trips.components.PlanRow
import dev.waypoint.feature.trips.components.StayRow
import dev.waypoint.feature.trips.components.TripFormat

/** Callbacks the itinerary needs; grouped so the tab's signature stays readable. */
internal class ItineraryActions(
    val openFlight: (Long) -> Unit,
    val removeFlight: (Long) -> Unit,
    val editStay: (Long) -> Unit,
    val editPlan: (Long) -> Unit,
    val addFlights: () -> Unit,
)

internal fun LazyListScope.itineraryTab(o: TripOverview, state: TripDetailUiState, times: TimeDisplay, actions: ItineraryActions) {
    item("summary") { SummaryCard(o, state) }
    state.documents.map { it.doc }.insuranceHotline()?.let { ins -> item("insurance") { InsuranceShortcut(ins.title, ins.reference, ins.phone!!) } }
    state.map?.let { m -> item("map") { FlightMap(points = m.points, routes = m.routes, labels = m.labels, height = 240.dp, padDegrees = 6.0) } }
    item("itinerary") { ItineraryCard(o, state, times, actions) }
    if (o.summary.airborneEstimated) {
        item("note") {
            Text(
                "Some flight times are estimated from distance until the flights have actual or scheduled times.",
                style = MaterialTheme.typography.bodySmall,
                color = WaypointTheme.colors.textTertiary,
            )
        }
    }
}

@Composable
private fun SummaryCard(o: TripOverview, state: TripDetailUiState) {
    val s = o.summary
    SectionCard(accent = if (s.phase == TripPhase.IN_PROGRESS) WaypointTheme.colors.statusInAir else null) {
        Text(TripFormat.phase(s, state.today), style = MaterialTheme.typography.labelLarge, color = if (s.phase == TripPhase.IN_PROGRESS) WaypointTheme.colors.statusInAir else WaypointTheme.colors.textSecondary)
        Text(TripFormat.dates(s.start, s.end) ?: "No dates yet", style = MaterialTheme.typography.headlineSmall)
        TripFormat.days(s.days)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary) }
        o.trip.stays.firstOrNull { it.isTonight(state.today) }?.let { t ->
            Spacer(Modifier.height(Spacing.sm))
            Text("Tonight: ${t.name}", style = MaterialTheme.typography.titleMedium, color = WaypointTheme.colors.statusInAir)
        }
        if (s.route.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Text(s.route, style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(Modifier.fillMaxWidth()) {
            InfoTile("Flights", "${s.legs - s.cancelledLegs}", Modifier.weight(1f))
            InfoTile("Distance", s.distanceKm.takeIf { it > 0 }?.let { TripFormat.distance(it, state.useMiles) }, Modifier.weight(1.4f))
        }
        Spacer(Modifier.height(Spacing.md))
        Row(Modifier.fillMaxWidth()) {
            InfoTile("In the air", s.airborne.takeIf { !it.isZero }?.let(Countdown::formatDuration), Modifier.weight(1f))
            InfoTile("Countries", s.countryCodes.size.takeIf { it > 0 }?.toString(), Modifier.weight(1.4f))
        }
        if (s.stays > 0 || s.plans > 0) {
            Spacer(Modifier.height(Spacing.md))
            Row(Modifier.fillMaxWidth()) {
                InfoTile("Nights booked", "${s.stayNights}" + (s.days?.let { d -> " of ${(d - 1).coerceAtLeast(0)}" } ?: ""), Modifier.weight(1f))
                InfoTile("Plans", "${s.plans}", Modifier.weight(1.4f))
            }
        }
        if (s.cancelledLegs > 0) {
            Spacer(Modifier.height(Spacing.sm))
            Text("${s.cancelledLegs} cancelled leg" + (if (s.cancelledLegs == 1) "" else "s") + " not counted", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.statusCancelled)
        }
    }
}

/** One tap to the insurer's emergency line: the thing you need when something goes wrong abroad. */
@Composable
private fun InsuranceShortcut(title: String, policy: String?, phone: String) {
    val context = LocalContext.current
    SectionCard(onClick = { DocumentIntents.call(context, phone) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text("Travel insurance", style = MaterialTheme.typography.labelMedium, color = WaypointTheme.colors.textTertiary)
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(policy?.let { "Policy $it" }, phone).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textSecondary)
            }
            Icon(Icons.Rounded.Phone, contentDescription = "Call insurer", tint = WaypointTheme.colors.statusOnTime)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItineraryCard(o: TripOverview, state: TripDetailUiState, times: TimeDisplay, actions: ItineraryActions) {
    val byFlight = o.trip.flights.associateBy { it.flight.id }
    val docsPerPlan = state.documents.mapNotNull { it.doc.planId }.groupingBy { it }.eachCount()
    val entries = TripTimeline.build(o.trip.legs.map { it.flight }, o.summary, o.trip.stays, o.trip.plans)
    SectionCard(title = "Itinerary") {
        if (entries.isEmpty()) {
            Text("Nothing here yet. Add flights, places to stay and other bookings.", style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary)
        }
        entries.forEachIndexed { i, e ->
            if (i > 0 && e !is TimelineEntry.Ground) HorizontalDivider(color = WaypointTheme.colors.outline)
            when (e) {
                is TimelineEntry.Leg -> byFlight[e.flight.id]?.let { l ->
                    val id = e.flight.id
                    LegRow(l, times, isNext = id == o.summary.nextLegId && o.summary.phase != TripPhase.COMPLETED, onOpen = { actions.openFlight(id) }, onRemove = { actions.removeFlight(id) })
                }
                is TimelineEntry.Ground -> GapRow(e.gap)
                is TimelineEntry.Lodging -> StayRow(e.stay, times, state.today) { actions.editStay(e.stay.id) }
                is TimelineEntry.Booking -> PlanRow(e.plan, times, docsPerPlan[e.plan.id] ?: 0) { actions.editPlan(e.plan.id) }
            }
        }
        FlowRow(Modifier.padding(top = Spacing.sm)) {
            AddButton(Icons.Rounded.Add, "Flights", actions.addFlights)
            AddButton(Icons.Rounded.Hotel, "Stay") { actions.editStay(0) }
            AddButton(Icons.Rounded.TravelExplore, "Plan") { actions.editPlan(0) }
        }
    }
}

@Composable
private fun AddButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.padding(start = Spacing.xs))
        Text(label)
    }
}
