package dev.waypoint.feature.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.model.FlightWithBooking
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntryPoint {
    fun flights(): FlightRepository
    fun settings(): SettingsRepository
}

/** Snapshot rendered into the widget; computed in [provideGlance] off the main thread. */
internal data class WidgetModel(val item: FlightWithBooking?, val use24Hour: Boolean, val now: Instant)

class NextFlightWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val now = Instant.now()
        val next = ep.flights().observeFlights().first()
            .filter { !it.flight.isHistorical && !it.flight.live.isCancelled && !it.flight.live.hasLanded }
            .filter { (it.flight.live.arrival.best ?: Instant.MAX).isAfter(now) }
            .minByOrNull { it.flight.live.departure.best ?: Instant.MAX }
        val model = WidgetModel(next, ep.settings().current().use24HourClock, now)
        provideContent { GlanceTheme { Content(context, model) } }
    }

    @Composable
    private fun Content(context: Context, m: WidgetModel) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)!!.apply {
            m.item?.let { putExtra(dev.waypoint.core.common.AppLinks.EXTRA_FLIGHT_ID, it.flight.id) }
        }
        val title = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        val body = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp)
        val big = TextStyle(color = GlanceTheme.colors.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).cornerRadius(20.dp).padding(14.dp).clickable(actionStartActivity(launch)),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            val item = m.item
            if (item == null) {
                Text("No upcoming flights", style = title)
                Text("Tap to add one", style = body)
                return@Column
            }
            val f = item.flight
            val dep = f.live.departure.best
            val t = TimeFormats(m.use24Hour)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text("${f.label}  ${f.origin.code} → ${f.destination.code}", style = title, modifier = GlanceModifier.defaultWeight())
                Text(StatusSummaries.of(f.live).label, style = body)
            }
            Spacer(GlanceModifier.height(6.dp))
            val countdown = when {
                f.live.hasDeparted -> f.live.arrival.best?.let { "Lands ${t.clock(it, f.destination.timeZone)}" } ?: "In the air"
                dep != null -> "in " + Countdown.format(Duration.between(m.now, dep))
                else -> ""
            }
            Text(countdown, style = big)
            val details = listOfNotNull(
                dep?.let { "Departs ${t.clock(it, f.origin.timeZone)}" },
                f.live.departureGate?.let { "Gate $it" } ?: f.live.departureTerminal?.let { "T$it" },
                item.booking?.seat?.let { "Seat $it" },
            ).joinToString(" · ")
            Text(details, style = body)
        }
    }
}

class NextFlightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextFlightWidget()
}
