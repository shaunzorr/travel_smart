package dev.waypoint.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.waypoint.core.common.geo.GreatCircle
import dev.waypoint.core.common.geo.LatLon
import dev.waypoint.core.designsystem.theme.WaypointTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@Immutable
data class MapRoute(val from: LatLon, val to: LatLon, val highlighted: Boolean = true)

/** The aircraft's estimated position; [bearing] in degrees clockwise from north. */
@Immutable
data class MapPlane(val position: LatLon, val bearing: Double, val progress: Double)

/** A place name. Higher [priority] wins label collisions; [emphasis] = bold (route endpoints). */
@Immutable
data class MapLabel(val text: String, val position: LatLon, val priority: Int = 0, val emphasis: Boolean = false)

@OptIn(FlowPreview::class)
/**
 * Offline satellite map: NASA Blue Marble imagery (bundled), great-circle routes, place names.
 * Auto-fits [points]; pinch to zoom, drag to pan. Equirectangular projection throughout, which
 * matches the imagery exactly. Labels stay a constant size while zooming and are culled on overlap.
 */
@Composable
fun FlightMap(
    points: List<LatLon>,
    routes: List<MapRoute>,
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
    plane: MapPlane? = null,
    labels: List<MapLabel> = emptyList(),
    padDegrees: Double = 12.0,
) {
    if (points.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val land = remember { WorldMap.rings(context) }
    val measurer = rememberTextMeasurer()
    val arcs = remember(routes) { routes.map { r -> r to GreatCircle.splitAtAntimeridian(GreatCircle.path(r.from, r.to, 64)) } }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val gestures = rememberTransformableState { z, p, _ ->
        zoom = (zoom * z).coerceIn(1f, 8f)
        pan += p
    }
    val c = WaypointTheme.colors

    BoxWithConstraints(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A1628))) {
        val size = with(density) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val view = remember(points, size, padDegrees) { Viewport.fit(points, size, padDegrees) }

        // Decode the visible satellite region (with margin for panning) once per viewport.
        var imagery by remember { mutableStateOf<Pair<ImageBitmap, DoubleArray>?>(null) }
        LaunchedEffect(view) {
            imagery = withContext(Dispatchers.IO) {
                val m = 0.6
                SatelliteImagery.decode(
                    context,
                    view.minLon - view.spanLon * m, view.minLat - view.spanLat * m,
                    view.maxLon + view.spanLon * m, view.maxLat + view.spanLat * m,
                    targetWidthPx = (size.width * 3.2).roundToInt(), // sharp up to ~2x zoom
                )?.let { (bmp, box) -> bmp.asImageBitmap() to box }
            }
        }

        // Sharper NASA tiles for whatever is on screen (cached on disk; downloaded when online).
        val tiles = remember { mutableStateMapOf<TileKey, ImageBitmap>() }
        LaunchedEffect(view) {
            snapshotFlow { Triple(zoom, pan, size) }
                .debounce(250)
                .collectLatest { (z, p, sz) ->
                    val degPerPx = 1.0 / (view.scale * z)
                    var level = GibsTiles.levelFor(degPerPx)
                    if (level <= GibsTiles.BASE_LEVEL) return@collectLatest
                    // Visible box: invert the zoom/pan transform at the screen corners.
                    val cxPx = sz.width / 2.0; val cyPx = sz.height / 2.0
                    fun lonAt(x: Double) = view.cx + (((x - cxPx - p.x) / z + cxPx) - view.width / 2.0) / view.scale
                    fun latAt(y: Double) = view.cy - (((y - cyPx - p.y) / z + cyPx) - view.height / 2.0) / view.scale
                    val w = lonAt(0.0); val e = lonAt(sz.width.toDouble()); val n = latAt(0.0); val s = latAt(sz.height.toDouble())
                    var keys = GibsTiles.tilesFor(w, s, e, n, level)
                    while (keys.size > 24 && level > GibsTiles.BASE_LEVEL + 1) { level--; keys = GibsTiles.tilesFor(w, s, e, n, level) }
                    // Keep memory bounded: drop tiles from other levels once we're at a new one.
                    tiles.keys.filter { it.level != level && it !in keys }.forEach { tiles.remove(it) }
                    coroutineScope {
                        keys.filter { it !in tiles }.forEach { k ->
                            launch { GibsTiles.load(context, k)?.let { tiles[k] = it } }
                        }
                    }
                }
        }

        Canvas(Modifier.fillMaxSize().transformable(gestures)) {
            val center = Offset(this.size.width / 2, this.size.height / 2)
            fun toScreen(lon: Double, lat: Double): Offset {
                val base = Offset(view.x(lon), view.y(lat))
                return (base - center) * zoom + center + pan
            }

            val img = imagery
            if (img != null) {
                val (bmp, box) = img
                val tl = toScreen(box[0], box[3])
                val br = toScreen(box[2], box[1])
                drawImage(bmp, dstOffset = androidx.compose.ui.unit.IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                    dstSize = IntSize((br.x - tl.x).roundToInt(), (br.y - tl.y).roundToInt()))
                // Sharper tiles over the base, lowest level first.
                for ((k, bmp) in tiles.entries.sortedBy { it.key.level }) {
                    val b = GibsTiles.bounds(k)
                    val tl = toScreen(b[0], b[1])
                    val br = toScreen(b[2], b[3])
                    drawImage(bmp, dstOffset = androidx.compose.ui.unit.IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                        dstSize = IntSize((br.x - tl.x).roundToInt() + 1, (br.y - tl.y).roundToInt() + 1))
                }
                drawRect(Color.Black.copy(alpha = 0.12f)) // slight dim so routes and labels pop
            } else {
                for (ring in land) {
                    val path = Path()
                    var i = 0
                    while (i < ring.size) {
                        val p = toScreen(ring[i].toDouble(), ring[i + 1].toDouble())
                        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                        i += 2
                    }
                    path.close()
                    drawPath(path, Color(0xFF22324A))
                }
            }

            val w = 2.4.dp.toPx()
            arcs.forEachIndexed { index, (route, parts) ->
                val color = if (route.highlighted) Color(0xFFFFD166) else Color.White.copy(alpha = 0.55f)
                val flown = if (index == 0 && plane != null) plane.progress else null
                for (part in parts) {
                    val path = Path()
                    part.forEachIndexed { i, p -> val s = toScreen(p.lon, p.lat); if (i == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y) }
                    val effect = if (flown != null) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null
                    drawPath(path, Color.Black.copy(alpha = 0.35f), style = Stroke(width = w + 2f, cap = StrokeCap.Round, pathEffect = effect))
                    drawPath(path, color, style = Stroke(width = w, cap = StrokeCap.Round, pathEffect = effect))
                }
                if (flown != null && flown > 0) {
                    for (part in GreatCircle.splitAtAntimeridian(GreatCircle.path(route.from, plane!!.position, 48))) {
                        val path = Path()
                        part.forEachIndexed { i, p -> val s = toScreen(p.lon, p.lat); if (i == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y) }
                        drawPath(path, color, style = Stroke(width = w * 1.3f, cap = StrokeCap.Round))
                    }
                }
            }
            for (p in points) {
                val s = toScreen(p.lon, p.lat)
                drawCircle(Color.Black.copy(alpha = 0.5f), radius = 5.dp.toPx(), center = s)
                drawCircle(Color.White, radius = 3.5.dp.toPx(), center = s)
            }
            // Keep labels clear of the plane icon.
            val reserved = plane?.let { pl -> val s = toScreen(pl.position.lon, pl.position.lat); val r = 18.dp.toPx(); listOf(Rect(s.x - r, s.y - r, s.x + r, s.y + r)) }.orEmpty()
            drawLabels(labels, measurer, ::toScreen, reserved)
            plane?.let { pl ->
                val s = toScreen(pl.position.lon, pl.position.lat)
                drawCircle(c.accent.copy(alpha = 0.35f), radius = 16.dp.toPx(), center = s)
                rotate(pl.bearing.toFloat(), s) { drawPlane(s, 11.dp.toPx(), Color.White) }
            }
        }
        Text(
            "Imagery: NASA Blue Marble",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 9.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
        )
    }
}

/** Fitted equirectangular viewport (before zoom/pan). */
private class Viewport(val cx: Double, val cy: Double, val scale: Double, val width: Int, val height: Int) {
    val spanLon get() = width / scale
    val spanLat get() = height / scale
    val minLon get() = cx - spanLon / 2
    val maxLon get() = cx + spanLon / 2
    val minLat get() = cy - spanLat / 2
    val maxLat get() = cy + spanLat / 2
    fun x(lon: Double) = (width / 2.0 + (lon - cx) * scale).toFloat()
    fun y(lat: Double) = (height / 2.0 - (lat - cy) * scale).toFloat()

    override fun equals(other: Any?) = other is Viewport && other.cx == cx && other.cy == cy && other.scale == scale && other.width == width && other.height == height
    override fun hashCode() = listOf(cx, cy, scale, width, height).hashCode()

    companion object {
        fun fit(points: List<LatLon>, size: IntSize, pad: Double): Viewport {
            val minLon = (points.minOf { it.lon } - pad).coerceAtLeast(-180.0)
            val maxLon = (points.maxOf { it.lon } + pad).coerceAtMost(180.0)
            val minLat = (points.minOf { it.lat } - pad).coerceAtLeast(-85.0)
            val maxLat = (points.maxOf { it.lat } + pad).coerceAtMost(85.0)
            val spanLon = (maxLon - minLon).coerceAtLeast(20.0)
            val spanLat = (maxLat - minLat).coerceAtLeast(14.0)
            val scale = minOf(size.width / spanLon, size.height / spanLat).coerceAtLeast(0.1)
            return Viewport((minLon + maxLon) / 2, (minLat + maxLat) / 2, scale, size.width.coerceAtLeast(1), size.height.coerceAtLeast(1))
        }
    }
}

/** Greedy placement by priority: a label is skipped if it would overlap one already drawn. */
private fun DrawScope.drawLabels(labels: List<MapLabel>, measurer: androidx.compose.ui.text.TextMeasurer, toScreen: (Double, Double) -> Offset, reserved: List<Rect>) {
    val placed = reserved.toMutableList()
    val bounds = Rect(Offset.Zero, size)
    for (l in labels.sortedByDescending { it.priority }) {
        val style = TextStyle(
            color = Color.White,
            fontSize = if (l.emphasis) 13.sp else 11.sp,
            fontWeight = if (l.emphasis) FontWeight.Bold else FontWeight.Medium,
            shadow = Shadow(Color.Black, Offset(0f, 1f), blurRadius = 4f),
        )
        val layout = measurer.measure(l.text, style)
        val p = toScreen(l.position.lon, l.position.lat)
        val topLeft = Offset(p.x + 6.dp.toPx(), p.y - layout.size.height / 2f)
        val rect = Rect(topLeft, Size(layout.size.width.toFloat(), layout.size.height.toFloat()))
        if (!bounds.overlaps(rect) || placed.any { it.overlaps(rect.inflate(2f)) }) continue
        placed += rect
        if (!l.emphasis) drawCircle(Color.White.copy(alpha = 0.8f), radius = 1.8.dp.toPx(), center = p)
        drawText(layout, topLeft = topLeft)
    }
}

/** Simple top-down airliner glyph pointing up (north) before rotation. */
private fun DrawScope.drawPlane(c: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - s)
        lineTo(c.x + s * 0.18f, c.y - s * 0.3f)
        lineTo(c.x + s, c.y + s * 0.15f)
        lineTo(c.x + s, c.y + s * 0.35f)
        lineTo(c.x + s * 0.18f, c.y + s * 0.1f)
        lineTo(c.x + s * 0.12f, c.y + s * 0.7f)
        lineTo(c.x + s * 0.45f, c.y + s)
        lineTo(c.x - s * 0.45f, c.y + s)
        lineTo(c.x - s * 0.12f, c.y + s * 0.7f)
        lineTo(c.x - s * 0.18f, c.y + s * 0.1f)
        lineTo(c.x - s, c.y + s * 0.35f)
        lineTo(c.x - s, c.y + s * 0.15f)
        lineTo(c.x - s * 0.18f, c.y - s * 0.3f)
        close()
    }
    drawPath(p, Color.Black.copy(alpha = 0.4f), style = Stroke(width = 3f))
    drawPath(p, color)
}
