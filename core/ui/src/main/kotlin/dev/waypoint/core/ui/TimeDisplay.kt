package dev.waypoint.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.common.time.ZoneMath
import java.time.Instant
import java.time.ZoneId

/**
 * Airport-local time first, the user's home time second — the brief's rule for every
 * displayed flight time.
 */
@Immutable
class TimeDisplay(use24Hour: Boolean, val homeZone: ZoneId) {
    private val f = TimeFormats(use24Hour)

    fun local(instant: Instant, zone: ZoneId): String = f.clock(instant, zone)
    fun localWithDay(instant: Instant, zone: ZoneId): String = f.dayAndClock(instant, zone)
    fun day(instant: Instant, zone: ZoneId): String = f.day(instant, zone)

    /** "8:15 PM home" when the airport's offset differs from home at that instant, else null. */
    fun homeLine(instant: Instant, airportZone: ZoneId): String? {
        if (ZoneMath.offsetDifference(homeZone, airportZone, instant).isZero) return null
        return f.dayAndClock(instant, homeZone) + " home"
    }

    /** "Manila is 3h ahead of home" style label. */
    fun differenceLine(instant: Instant, airportZone: ZoneId, placeName: String): String {
        val d = ZoneMath.offsetDifference(homeZone, airportZone, instant)
        if (d.isZero) return "$placeName is on home time"
        val dir = if (d.isNegative) "behind" else "ahead of"
        return "$placeName is ${ZoneMath.describeOffset(d).trimStart('+', '−')} $dir home"
    }
}

@Composable
fun rememberTimeDisplay(use24Hour: Boolean, homeZone: ZoneId?): TimeDisplay {
    val zone = homeZone ?: ZoneId.systemDefault()
    return remember(use24Hour, zone) { TimeDisplay(use24Hour, zone) }
}
