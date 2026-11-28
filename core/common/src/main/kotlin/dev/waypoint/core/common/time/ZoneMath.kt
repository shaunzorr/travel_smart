package dev.waypoint.core.common.time

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object ZoneMath {

    /**
     * Offset of [target] relative to [reference] at [at] (DST aware). Positive means
     * the target is ahead, e.g. Manila vs Perth = 0h, Singapore vs London in July = +7h.
     */
    fun offsetDifference(reference: ZoneId, target: ZoneId, at: Instant): Duration {
        val ref = reference.rules.getOffset(at).totalSeconds
        val tgt = target.rules.getOffset(at).totalSeconds
        return Duration.ofSeconds((tgt - ref).toLong())
    }

    /** "+3h", "−1h 30m", "same time". */
    fun describeOffset(diff: Duration): String {
        if (diff.isZero) return "same time"
        val sign = if (diff.isNegative) "−" else "+"
        val abs = diff.abs()
        val h = abs.toHours()
        val m = abs.toMinutesPart()
        return buildString {
            append(sign)
            if (h > 0) append("${h}h")
            if (m > 0) { if (h > 0) append(' '); append("${m}m") }
        }
    }

    /**
     * Interprets a wall-clock time at an airport. Gaps (spring forward) shift later,
     * overlaps (fall back) take the earlier offset — java.time's documented behaviour.
     */
    fun localToInstant(date: LocalDate, time: LocalTime, zone: ZoneId): Instant =
        ZonedDateTime.of(LocalDateTime.of(date, time), zone).toInstant()

    fun localDate(instant: Instant, zone: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()

    /** Calendar-day difference between two local dates of the same journey: "+1" for next-day arrival. */
    fun dayShift(departure: Instant, departureZone: ZoneId, arrival: Instant, arrivalZone: ZoneId): Long =
        java.time.temporal.ChronoUnit.DAYS.between(localDate(departure, departureZone), localDate(arrival, arrivalZone))
}
