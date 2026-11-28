package dev.waypoint.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.designsystem.theme.WaypointTheme

@Immutable
data class MapRoute(val from: LatLon, val to: LatLon, val highlighted: Boolean = true)

/** The aircraft's estimated position; [bearing] in degrees clockwise from north. */
@Immutable
data class MapPlane(val position: LatLon, val bearing: Double, val progress: Double)

/**
 * Offline map: equirectangular projection of bundled Natural Earth land with great-circle arcs.
 * Auto-fits [points]; pinch to zoom, drag to pan. With a [plane], the flown part of the
 * first route is drawn solid and the rest dashed.
 */
@Composable
fun FlightMap(
    points: List<LatLon>,
    routes: List<MapRoute>,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp,
    plane: MapPlane? = null,
    padDegrees: Double = 12.0,
) {
    if (points.isEmpty()) return
    val context = LocalContext.current
    val land = remember { WorldMap.rings(context) }
    val arcs = remember(routes) {
        routes.map { r -> r to GreatCircle.splitAtAntimeridian(GreatCircle.path(r.from, r.to, 64)) }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val gestures = rememberTransformableState { z, p, _ ->
        zoom = (zoom * z).coerceIn(1f, 10f)
        pan += p
    }
    val c = WaypointTheme.colors

    Canvas(
        modifier.fillMaxWidth().height(height).background(c.background, RoundedCornerShape(12.dp)).clipToBounds().transformable(gestures),
    ) {
        val minLon = (points.minOf { it.lon } - padDegrees).coerceAtLeast(-180.0)
        val maxLon = (points.maxOf { it.lon } + padDegrees).coerceAtMost(180.0)
        val minLat = (points.minOf { it.lat } - padDegrees).coerceAtLeast(-85.0)
        val maxLat = (points.maxOf { it.lat } + padDegrees).coerceAtMost(85.0)
        val spanLon = (maxLon - minLon).coerceAtLeast(25.0)
        val spanLat = (maxLat - minLat).coerceAtLeast(18.0)
        val scale = minOf(size.width / spanLon, size.height / spanLat).toFloat()
        val cx = ((minLon + maxLon) / 2).toFloat()
        val cy = ((minLat + maxLat) / 2).toFloat()
        fun x(lon: Double) = size.width / 2 + (lon.toFloat() - cx) * scale
        fun y(lat: Double) = size.height / 2 - (lat.toFloat() - cy) * scale

        withTransform({
            translate(pan.x, pan.y)
            scale(zoom, zoom, Offset(size.width / 2, size.height / 2))
        }) {
            for (ring in land) {
                val path = Path()
                var i = 0
                while (i < ring.size) {
                    val px = x(ring[i].toDouble()); val py = y(ring[i + 1].toDouble())
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    i += 2
                }
                path.close()
                drawPath(path, c.surfaceRaised)
            }
            val w = 2.2f / zoom
            arcs.forEachIndexed { index, (route, parts) ->
                val color = if (route.highlighted) c.accent else c.textTertiary
                val flown = if (index == 0 && plane != null) plane.progress else null
                for (part in parts) {
                    val path = Path()
                    part.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.lon), y(p.lat)) else path.lineTo(x(p.lon), y(p.lat)) }
                    val style = if (flown != null) {
                        Stroke(width = w, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f / zoom, 6f / zoom)))
                    } else {
                        Stroke(width = w, cap = StrokeCap.Round)
                    }
                    drawPath(path, color.copy(alpha = if (route.highlighted) 0.9f else 0.6f), style = style)
                }
                if (flown != null && flown > 0) {
                    // Solid overlay for the part already flown.
                    val flownPts = GreatCircle.path(route.from, plane!!.position, 48)
                    for (part in GreatCircle.splitAtAntimeridian(flownPts)) {
                        val path = Path()
                        part.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.lon), y(p.lat)) else path.lineTo(x(p.lon), y(p.lat)) }
                        drawPath(path, color, style = Stroke(width = w * 1.3f, cap = StrokeCap.Round))
                    }
                }
            }
            for (p in points) drawCircle(c.textPrimary, radius = 3.5f / zoom, center = Offset(x(p.lon), y(p.lat)))
            plane?.let { pl ->
                val center = Offset(x(pl.position.lon), y(pl.position.lat))
                drawCircle(c.accent.copy(alpha = 0.25f), radius = 14f / zoom, center = center)
                rotate(pl.bearing.toFloat(), center) { drawPlane(center, 9f / zoom, c.textPrimary) }
            }
        }
    }
}

/** Simple top-down airliner glyph pointing up (north) before rotation. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlane(c: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - s)                       // nose
        lineTo(c.x + s * 0.18f, c.y - s * 0.3f)
        lineTo(c.x + s, c.y + s * 0.15f)           // right wing
        lineTo(c.x + s, c.y + s * 0.35f)
        lineTo(c.x + s * 0.18f, c.y + s * 0.1f)
        lineTo(c.x + s * 0.12f, c.y + s * 0.7f)
        lineTo(c.x + s * 0.45f, c.y + s)           // tail
        lineTo(c.x - s * 0.45f, c.y + s)
        lineTo(c.x - s * 0.12f, c.y + s * 0.7f)
        lineTo(c.x - s * 0.18f, c.y + s * 0.1f)
        lineTo(c.x - s, c.y + s * 0.35f)
        lineTo(c.x - s, c.y + s * 0.15f)           // left wing
        lineTo(c.x - s * 0.18f, c.y - s * 0.3f)
        close()
    }
    drawPath(p, color)
}
