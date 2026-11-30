package dev.waypoint.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class PlanKind(val label: String) {
    CAR_RENTAL("Car hire"),
    TRAIN("Train"),
    BUS("Bus / coach"),
    FERRY("Ferry / cruise"),
    TRANSFER("Transfer / taxi"),
    ACTIVITY("Tour / activity"),
    RESTAURANT("Restaurant"),
    EVENT("Event / show"),
    OTHER("Other"),
    ;

    /** Kinds that go somewhere: show from → to. */
    val isTransport: Boolean get() = this in setOf(CAR_RENTAL, TRAIN, BUS, FERRY, TRANSFER)
}

/**
 * Any other booking on a trip: car hire, trains, tours, dinners. Dates/times are local to
 * [timeZone]; the end is optional (a dinner has none; a car hire's end is the drop-off).
 */
data class Plan(
    val id: Long = 0,
    val tripId: Long,
    val kind: PlanKind,
    val title: String,
    val startDate: LocalDate,
    val startTime: LocalTime? = null,
    val endDate: LocalDate? = null,
    val endTime: LocalTime? = null,
    val timeZone: ZoneId,
    /** Pick-up / departure / venue. */
    val location: String? = null,
    /** Drop-off / arrival (transport only). */
    val endLocation: String? = null,
    val confirmation: String? = null,
    val phone: String? = null,
    val link: String? = null,
    val notes: String? = null,
    val createdAt: Instant,
) {
    val startAt: Instant get() = startDate.atTime(startTime ?: LocalTime.NOON).atZone(timeZone).toInstant()
    val endAt: Instant? get() = endDate?.let { it.atTime(endTime ?: LocalTime.NOON).atZone(timeZone).toInstant() }
    val lastDate: LocalDate get() = endDate ?: startDate
}
