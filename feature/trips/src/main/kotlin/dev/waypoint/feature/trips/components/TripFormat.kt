package dev.waypoint.feature.trips.components

import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.core.domain.trips.TripSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Display strings for trips. Pure, so the list and detail screens read the same. */
internal object TripFormat {
    private val DAY = DateTimeFormatter.ofPattern("d")
    private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM")
    private val FULL = DateTimeFormatter.ofPattern("d MMM yyyy")

    /** "10 – 17 Dec 2026", "28 Nov – 3 Dec 2026", "28 Dec 2026 – 3 Jan 2027". */
    fun dates(start: LocalDate?, end: LocalDate?): String? {
        if (start == null) return null
        val e = end ?: start
        return when {
            start == e -> start.format(FULL)
            start.year != e.year -> "${start.format(FULL)} – ${e.format(FULL)}"
            start.month != e.month -> "${start.format(DAY_MONTH)} – ${e.format(FULL)}"
            else -> "${start.format(DAY)} – ${e.format(FULL)}"
        }
    }

    fun days(n: Int?): String? = n?.let { if (it == 1) "1 day" else "$it days" }

    fun phase(s: TripSummary, today: LocalDate): String = when (s.phase) {
        TripPhase.IN_PROGRESS -> "Happening now"
        TripPhase.COMPLETED -> "Done"
        TripPhase.EMPTY -> "All legs cancelled"
        TripPhase.PLANNING -> "Planning"
        TripPhase.UPCOMING -> when (val d = s.start?.let { ChronoUnit.DAYS.between(today, it) }) {
            null -> "Upcoming"
            0L -> "Today"
            1L -> "Tomorrow"
            else -> if (d < 0) "Upcoming" else "In $d days"
        }
    }

    fun distance(km: Double, miles: Boolean): String =
        if (miles) "${number(GeoMath.kmToMiles(km))} mi" else "${number(km)} km"

    fun flights(n: Int): String = if (n == 1) "1 flight" else "$n flights"

    /** "3 flights · 6,550 km · 10h in the air". */
    fun statsLine(s: TripSummary, miles: Boolean): String = listOfNotNull(
        (s.legs - s.cancelledLegs).takeIf { it > 0 || s.stays == 0 }?.let(::flights),
        s.stayNights.takeIf { it > 0 }?.let(::nights),
        s.distanceKm.takeIf { it > 0 }?.let { distance(it, miles) },
        s.airborne.takeIf { !it.isZero }?.let { Countdown.formatDuration(it) + " in the air" },
    ).joinToString(" · ")

    fun nights(n: Int): String = if (n == 1) "1 night" else "$n nights"

    private fun number(d: Double) = String.format(Locale.US, "%,.0f", d)
}
