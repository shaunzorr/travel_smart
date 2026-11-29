package dev.waypoint.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class StayKind(val label: String) {
    HOTEL("Hotel"),
    RENTAL("Airbnb / rental"),
    HOSTEL("Hostel"),
    FRIENDS("Friends & family"),
    OTHER("Other"),
}

/**
 * Somewhere you sleep on a trip. Always belongs to a trip. Dates are local to [timeZone] (the
 * place, not the phone); times are optional and fall back to typical check-in/out for ordering.
 */
data class Stay(
    val id: Long = 0,
    val tripId: Long,
    val kind: StayKind = StayKind.HOTEL,
    val name: String,
    val address: String? = null,
    val checkIn: LocalDate,
    val checkOut: LocalDate,
    val checkInTime: LocalTime? = null,
    val checkOutTime: LocalTime? = null,
    val timeZone: ZoneId,
    val confirmation: String? = null,
    val phone: String? = null,
    val link: String? = null,
    val notes: String? = null,
    val createdAt: Instant,
) {
    val nights: Int get() = ChronoUnit.DAYS.between(checkIn, checkOut).toInt().coerceAtLeast(0)
    val checkInAt: Instant get() = checkIn.atTime(checkInTime ?: DEFAULT_CHECK_IN).atZone(timeZone).toInstant()
    val checkOutAt: Instant get() = checkOut.atTime(checkOutTime ?: DEFAULT_CHECK_OUT).atZone(timeZone).toInstant()
    val length: Duration get() = Duration.between(checkInAt, checkOutAt)

    /** True on the nights you sleep here: check-in date up to, not including, check-out date. */
    fun isTonight(today: LocalDate): Boolean = !today.isBefore(checkIn) && today.isBefore(checkOut)

    companion object {
        val DEFAULT_CHECK_IN: LocalTime = LocalTime.of(15, 0)
        val DEFAULT_CHECK_OUT: LocalTime = LocalTime.of(11, 0)
    }
}
