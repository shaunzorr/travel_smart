package dev.waypoint.feature.widget

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.common.AppLinks
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.domain.status.StatusTone
import dev.waypoint.core.model.FlightWithBooking
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntryPoint {
    fun flights(): FlightRepository
    fun settings(): SettingsRepository
    fun reference(): ReferenceRepository
}

/** Snapshot rendered into the widget; computed in [provideGlance] off the main thread. */
internal data class WidgetModel(
    val item: FlightWithBooking?,
    val use24Hour: Boolean,
    val now: Instant,
    val airlineName: String?,
    val airlineCode: String?,
)

private object W {
    val white = ColorProvider(Color.White)
    val primary = ColorProvider(Color(0xFFE6EAF0))
    val secondary = ColorProvider(Color(0xFF97A2B0))
    val tertiary = ColorProvider(Color(0xFF6B7684))
    val accent = ColorProvider(Color(0xFF6AA8FF))
    val track = ColorProvider(Color(0x33FFFFFF))

    fun tone(t: StatusTone) = ColorProvider(
        when (t) {
            StatusTone.ON_TIME -> Color(0xFF39D98A)
            StatusTone.ARRIVING_LATE -> Color(0xFF5EC8E5)
            StatusTone.MINOR_DELAY -> Color(0xFFF7B940)
            StatusTone.MAJOR_DELAY -> Color(0xFFFF7A45)
            StatusTone.CANCELLED -> Color(0xFFFF4D5E)
            StatusTone.IN_AIR -> Color(0xFF6AA8FF)
            StatusTone.NEUTRAL, StatusTone.DONE -> Color(0xFF97A2B0)
        },
    )

    /** Same palette idea as the in-app monogram: stable colour per airline. */
    fun badge(code: String?): ColorProvider {
        val palette = listOf(0xFF2F6FD6, 0xFF8B5CF6, 0xFF0F9D8A, 0xFFD9480F, 0xFFC2255C, 0xFF5C7CFA, 0xFF2B8A3E, 0xFFE67700)
        return ColorProvider(Color(palette[((code?.hashCode() ?: 0) and 0x7fffffff) % palette.size]))
    }
}

class NextFlightWidget : GlanceAppWidget() {

    /** 3x2 is the design target; 3x1 drops the times row, 4x2+ adds airline name and cities. */
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, TALL, WIDE, WIDE_TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val now = Instant.now()
        val next = ep.flights().observeFlights().first()
            .filter { !it.flight.isHistorical && !it.flight.live.isCancelled && !it.flight.live.hasLanded }
            .filter { (it.flight.live.arrival.best ?: Instant.MAX).isAfter(now) }
            .minByOrNull { it.flight.live.departure.best ?: Instant.MAX }
        val f = next?.flight
        val code = f?.operatingIdent?.let { FlightIdentParser.parse(it)?.airlineIata } ?: f?.ident?.airlineIata
        val model = WidgetModel(next, ep.settings().current().use24HourClock, now, ep.reference().airlineName(code), code)
        provideContent { WidgetContent(context, model) }
    }

    internal companion object {
        val SMALL = DpSize(160.dp, 70.dp)
        val MEDIUM = DpSize(180.dp, 110.dp)
        val TALL = DpSize(180.dp, 150.dp)
        val WIDE = DpSize(260.dp, 110.dp)
        val WIDE_TALL = DpSize(260.dp, 150.dp)
    }
}

/** Widget UI, separate from data loading so it can be rendered in tests. */
@Composable
internal fun WidgetContent(context: Context, m: WidgetModel) {
    val size = LocalSize.current
    val launch = (context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: android.content.Intent(android.content.Intent.ACTION_MAIN).setPackage(context.packageName)).apply {
        m.item?.let { putExtra(AppLinks.EXTRA_FLIGHT_ID, it.flight.id) }
    }
    // Height tiers: the countdown must always be fully visible; extras appear only when they fit.
    val short = size.height < 100.dp
    val tall = size.height >= 140.dp
    val wide = size.width >= NextFlightWidget.WIDE.width
    Column(
        GlanceModifier.fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg))
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = if (short) 8.dp else 12.dp)
            .clickable(actionStartActivity(launch)),
    ) {
        val item = m.item
        if (item == null) {
            Text("✈  No upcoming flights", style = TextStyle(color = W.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(4.dp))
            Text("Tap to add your next trip", style = TextStyle(color = W.secondary, fontSize = 12.sp))
            return@Column
        }
        val f = item.flight
        val live = f.live
        val status = StatusSummaries.of(live)
        val t = TimeFormats(m.use24Hour)
        val dep = live.departure.best
        // A manual/GPS takeoff counts as departed; landing shifts with a late takeoff.
        val departed = live.hasDeparted || f.manualTakeoffAt != null
        val timeline = dev.waypoint.core.domain.position.PositionEstimator.times(live, f.manualTakeoffAt)
        val arr = timeline?.second?.plus(dev.waypoint.core.domain.position.PositionEstimator.TAXI_IN) ?: live.arrival.best

        // Header: badge · flight (· route when short, · airline when wide) · status
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.size(22.dp).background(W.badge(m.airlineCode)).cornerRadius(6.dp), contentAlignment = Alignment.Center) {
                Text(m.airlineCode ?: "✈", style = TextStyle(color = W.white, fontSize = 9.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(GlanceModifier.width(8.dp))
            val title = when {
                short -> "${f.origin.code} ✈ ${f.destination.code}" // badge already identifies the airline
                wide && m.airlineName != null -> "${f.label}  ·  ${m.airlineName}"
                else -> f.label
            }
            Text(title, style = TextStyle(color = W.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(
                status.label,
                style = TextStyle(color = W.tone(status.tone), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                modifier = GlanceModifier.background(ImageProvider(R.drawable.widget_pill)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }

        if (!short) {
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(f.origin.code, style = TextStyle(color = W.white, fontSize = 22.sp, fontWeight = FontWeight.Bold))
                Text("  ✈  ", style = TextStyle(color = W.accent, fontSize = 14.sp))
                Text(f.destination.code, style = TextStyle(color = W.white, fontSize = 22.sp, fontWeight = FontWeight.Bold))
                if (wide) {
                    Spacer(GlanceModifier.width(10.dp))
                    Text("${f.origin.displayCity} → ${f.destination.displayCity}", style = TextStyle(color = W.tertiary, fontSize = 11.sp), maxLines = 1)
                }
            }
            if (tall) {
                Text(
                    listOfNotNull(dep?.let { t.clock(it, f.origin.timeZone) }, arr?.let { t.clock(it, f.destination.timeZone) }).joinToString("  →  "),
                    style = TextStyle(color = W.secondary, fontSize = 12.sp),
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())

        if (departed && timeline != null) {
            val (takeoff, landing) = timeline
            val total = Duration.between(takeoff, landing).toMillis().coerceAtLeast(1)
            val progress = (Duration.between(takeoff, m.now).toMillis().toFloat() / total).coerceIn(0f, 1f)
            LinearProgressIndicator(progress, GlanceModifier.fillMaxWidth().height(3.dp), color = W.accent, backgroundColor = W.track)
            Spacer(GlanceModifier.height(3.dp))
        }

        // Bottom: countdown (always) + where/seat
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(GlanceModifier.defaultWeight()) {
                if (tall) Text(if (departed) "LANDS IN" else "DEPARTS IN", style = TextStyle(color = W.tertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold))
                val target = if (departed) arr else dep
                if (target != null) WidgetCountdown(context, target, m.now, if (tall) 26f else 21f, prefix = if (tall) null else "in ")
            }
            Column(horizontalAlignment = Alignment.End) {
                if (departed) {
                    // In the air: landing time (and belt once known) beat gate and seat.
                    Text(live.baggageBelt?.let { "BELT $it" } ?: "LANDS", style = TextStyle(color = W.tertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold))
                    arr?.let { Text(t.clock(it, f.destination.timeZone), style = TextStyle(color = W.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1) }
                } else {
                    val where = listOfNotNull(live.departureTerminal?.let { "T$it" }, live.departureGate?.let { "Gate $it" }).joinToString(" · ")
                    if (where.isNotEmpty()) Text(where, style = TextStyle(color = W.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    item.booking?.seat?.let { Text("Seat $it", style = TextStyle(color = W.secondary, fontSize = 11.sp)) }
                }
            }
        }
    }
}

/**
 * Under 24 h: a native Chronometer counting down (H:MM:SS, ticks itself). Further out the
 * seconds are noise, so it's plain text like "3d 4h", refreshed after each poll.
 */
@Composable
private fun WidgetCountdown(context: Context, target: Instant, now: Instant, sizeSp: Float, prefix: String?) {
    val remaining = Duration.between(now, target)
    if (remaining.isNegative || remaining > Duration.ofHours(24)) {
        Text(
            (prefix ?: "") + if (remaining.isNegative) "now" else Countdown.format(remaining),
            style = TextStyle(color = W.accent, fontSize = sizeSp.sp, fontWeight = FontWeight.Bold),
        )
        return
    }
    // One native view, prefix included via the format string: Glance mis-measures an embedded
    // RemoteViews placed in a Row next to other text (it gets clipped). Separate layouts per
    // size for the same reason: resizing text at runtime clips too.
    val layout = if (sizeSp >= 24f) R.layout.widget_countdown else R.layout.widget_countdown_small
    val views = RemoteViews(context.packageName, layout).apply {
        setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + remaining.toMillis(), prefix?.let { "$it%s" }, true)
        setChronometerCountDown(R.id.countdown, true)
    }
    AndroidRemoteViews(views)
}

class NextFlightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextFlightWidget()
}
