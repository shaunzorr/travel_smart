package dev.waypoint.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.Airport

data class RouteMapData(val airports: List<Airport>, val routes: List<Pair<Airport, Airport>>)

/**
 * Offline route map: equirectangular projection of bundled Natural Earth land, great-circle arcs,
 * auto-fitted to the airports you've visited. Pinch to zoom, drag to pan.
 */
@Composable
internal fun RouteMapCard(data: RouteMapData) {
    if (data.airports.isEmpty()) return
    val context = LocalContext.current
    val land = remember { WorldMap.rings(context) }
    val arcs = remember(data) {
        data.routes.flatMap { (a, b) -> GreatCircle.splitAtAntimeridian(GreatCircle.path(LatLon(a.latitude, a.longitude), LatLon(b.latitude, b.longitude), 48)) }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val gestures = rememberTransformableState { z, p, _ ->
        zoom = (zoom * z).coerceIn(1f, 8f)
        pan += p
    }
    val c = WaypointTheme.colors

    SectionCard(title = "Route map") {
        Canvas(
            Modifier.fillMaxWidth().height(240.dp).background(c.background, RoundedCornerShape(12.dp)).clipToBounds().transformable(gestures),
        ) {
            // Fit the visited airports (padded) into the canvas, keeping the projection's 1:1 aspect.
            val pad = 12.0
            val minLon = (data.airports.minOf { it.longitude } - pad).coerceAtLeast(-180.0)
            val maxLon = (data.airports.maxOf { it.longitude } + pad).coerceAtMost(180.0)
            val minLat = (data.airports.minOf { it.latitude } - pad).coerceAtLeast(-85.0)
            val maxLat = (data.airports.maxOf { it.latitude } + pad).coerceAtMost(85.0)
            val spanLon = (maxLon - minLon).coerceAtLeast(30.0)
            val spanLat = (maxLat - minLat).coerceAtLeast(20.0)
            val scale = minOf(size.width / spanLon, size.height / spanLat).toFloat()
            val cx = ((minLon + maxLon) / 2).toFloat()
            val cy = ((minLat + maxLat) / 2).toFloat()
            fun x(lon: Float) = size.width / 2 + (lon - cx) * scale
            fun y(lat: Float) = size.height / 2 - (lat - cy) * scale

            withTransform({
                translate(pan.x, pan.y)
                scale(zoom, zoom, Offset(size.width / 2, size.height / 2))
            }) {
                val stroke = 1.2f / zoom
                for (ring in land) {
                    val path = Path()
                    var i = 0
                    while (i < ring.size) {
                        val px = x(ring[i]); val py = y(ring[i + 1])
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        i += 2
                    }
                    path.close()
                    drawPath(path, c.surfaceRaised)
                }
                for (arc in arcs) {
                    val path = Path()
                    arc.forEachIndexed { i, p ->
                        val px = x(p.lon.toFloat()); val py = y(p.lat.toFloat())
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(path, c.accent.copy(alpha = 0.85f), style = Stroke(width = 2f * stroke, cap = StrokeCap.Round))
                }
                for (a in data.airports) {
                    drawCircle(c.textPrimary, radius = 3.5f / zoom, center = Offset(x(a.longitude.toFloat()), y(a.latitude.toFloat())))
                }
            }
        }
        Text("${data.airports.size} airports · ${data.routes.size} routes · pinch to zoom", style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
    }
}
