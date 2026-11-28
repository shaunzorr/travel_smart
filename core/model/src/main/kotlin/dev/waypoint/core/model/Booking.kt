package dev.waypoint.core.model

import java.time.Instant

enum class CabinClass { ECONOMY, PREMIUM_ECONOMY, BUSINESS, FIRST, UNKNOWN }

enum class SeatType { WINDOW, MIDDLE, AISLE, UNKNOWN }

enum class SeatTypeSource { INFERRED, USER }

/** My personal details for a flight. Never sent anywhere. */
data class Booking(
    val flightId: Long,
    val bookingReference: String? = null,
    val seat: String? = null,
    val cabinClass: CabinClass = CabinClass.UNKNOWN,
    val seatType: SeatType = SeatType.UNKNOWN,
    val seatTypeSource: SeatTypeSource = SeatTypeSource.INFERRED,
    val checkInOpensAt: Instant? = null,
    val notes: String? = null,
    val notifications: FlightNotificationPrefs = FlightNotificationPrefs(),
    /** Overrides the default airport buffer for this flight (minutes before departure to be at the airport). */
    val leaveBufferMinutes: Int? = null,
    /** Overrides the default drive time to the airport for this flight. */
    val driveMinutes: Int? = null,
)

data class FlightNotificationPrefs(
    val changes: Boolean = true,
    val inboundWarnings: Boolean = true,
    val liveNotification: Boolean = true,
)
