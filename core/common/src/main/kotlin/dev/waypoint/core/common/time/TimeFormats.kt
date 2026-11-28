package dev.waypoint.core.common.time

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Formatting of instants in an airport's own zone. Patterns are explicit (not
 * locale-styled) so output is stable and the 12/24h choice follows the user's setting.
 */
class TimeFormats(private val use24Hour: Boolean, private val locale: Locale = Locale.ENGLISH) {
    private val clock = DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", locale)
    private val dayClock = DateTimeFormatter.ofPattern(if (use24Hour) "EEE d MMM, HH:mm" else "EEE d MMM, h:mm a", locale)
    private val day = DateTimeFormatter.ofPattern("EEE d MMM", locale)

    fun clock(instant: Instant, zone: ZoneId): String = clock.format(instant.atZone(zone))
    fun dayAndClock(instant: Instant, zone: ZoneId): String = dayClock.format(instant.atZone(zone))
    fun day(instant: Instant, zone: ZoneId): String = day.format(instant.atZone(zone))
}
