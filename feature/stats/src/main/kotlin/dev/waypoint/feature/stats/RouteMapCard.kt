package dev.waypoint.feature.stats

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.Airport
import dev.waypoint.core.ui.map.FlightMap
import dev.waypoint.core.ui.map.MapRoute

data class RouteMapData(
    val airports: List<Airport>,
    val routes: List<Pair<Airport, Airport>>,
    val labels: List<dev.waypoint.core.ui.map.MapLabel> = emptyList(),
)

@Composable
internal fun RouteMapCard(data: RouteMapData) {
    if (data.airports.isEmpty()) return
    val points = remember(data) { data.airports.map { LatLon(it.latitude, it.longitude) } }
    val routes = remember(data) { data.routes.map { (a, b) -> MapRoute(LatLon(a.latitude, a.longitude), LatLon(b.latitude, b.longitude)) } }
    SectionCard(title = "Route map") {
        FlightMap(points, routes, labels = data.labels)
        Text("${data.airports.size} airports · ${data.routes.size} routes · pinch to zoom", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
    }
}
