package dev.waypoint.core.model

enum class NotificationGroup(val label: String) {
    FLIGHT_CHANGES("Flight changes"),
    YOUR_AIRCRAFT("Your aircraft"),
    FLIGHT_REMINDERS("Flight reminders"),
    STAYS("Stays"),
    LIVE("Live"),
}

/**
 * Every notification Waypoint can post. The single switchboard behind Settings → Notifications:
 * anything that posts must check its kind first. Add new notifications here, nowhere else.
 */
enum class NotificationKind(val group: NotificationGroup, val label: String, val description: String) {
    DELAY(NotificationGroup.FLIGHT_CHANGES, "Delays", "Departure moves later past your delay threshold"),
    EARLY(NotificationGroup.FLIGHT_CHANGES, "Earlier times", "Departure moves earlier"),
    ARRIVAL_DELAY(NotificationGroup.FLIGHT_CHANGES, "Lands late", "Leaves on time but the arrival estimate slips"),
    GATE_ASSIGNED(NotificationGroup.FLIGHT_CHANGES, "Gate assigned", "Your departure gate is announced"),
    GATE_CHANGE(NotificationGroup.FLIGHT_CHANGES, "Gate changes", "The gate moves after it was assigned"),
    TERMINAL_CHANGE(NotificationGroup.FLIGHT_CHANGES, "Terminal changes", "The terminal changes"),
    CANCELLED(NotificationGroup.FLIGHT_CHANGES, "Cancellations", "The flight is cancelled"),
    DIVERTED(NotificationGroup.FLIGHT_CHANGES, "Diversions", "The flight lands somewhere else"),
    BOARDING(NotificationGroup.FLIGHT_CHANGES, "Boarding status", "When the data source reports boarding"),
    DEPARTED(NotificationGroup.FLIGHT_CHANGES, "Departed", "Pushback / takeoff"),
    LANDED(NotificationGroup.FLIGHT_CHANGES, "Landed", "Touchdown and arrival at the gate"),
    BAGGAGE_BELT(NotificationGroup.FLIGHT_CHANGES, "Baggage belt", "Which belt your bags come out on"),
    TIGHT_CONNECTION(NotificationGroup.FLIGHT_CHANGES, "Tight connections", "A delay squeezes a connection under an hour"),

    AIRCRAFT_SWAP(NotificationGroup.YOUR_AIRCRAFT, "Aircraft changes", "A different aircraft type or registration"),
    INBOUND_DELAYED(NotificationGroup.YOUR_AIRCRAFT, "Inbound delay warning", "Your plane is late on its previous flight"),
    INBOUND_DEPARTED(NotificationGroup.YOUR_AIRCRAFT, "Inbound departed", "Your plane has left its previous airport"),
    INBOUND_LANDED(NotificationGroup.YOUR_AIRCRAFT, "Inbound landed", "Your plane has arrived for your flight"),

    CHECK_IN_OPENS(NotificationGroup.FLIGHT_REMINDERS, "Check-in opens", "Online check-in window opens"),
    LEAVE_FOR_AIRPORT(NotificationGroup.FLIGHT_REMINDERS, "Leave for the airport", "Follows delays, using your buffer and drive time"),
    BOARDING_SOON(NotificationGroup.FLIGHT_REMINDERS, "Boarding soon", "About 45 minutes before departure"),
    PASSPORT(NotificationGroup.FLIGHT_REMINDERS, "Passport expiry", "Passport valid under 6 months after an international trip"),

    STAY_CHECK_IN(NotificationGroup.STAYS, "Stay check-in", "At your booked check-in time, with confirmation and address"),
    STAY_CHECK_OUT(NotificationGroup.STAYS, "Stay check-out", "An hour before your booked check-out time"),

    LIVE_COUNTDOWN(NotificationGroup.LIVE, "Live departure countdown", "Ongoing countdown in the final hours. Off also means slower updates near departure"),
    ;

    companion object {
        fun forEvent(type: FlightEventType): NotificationKind = when (type) {
            FlightEventType.DELAY -> DELAY
            FlightEventType.EARLY -> EARLY
            FlightEventType.ARRIVAL_DELAY -> ARRIVAL_DELAY
            FlightEventType.GATE_ASSIGNED -> GATE_ASSIGNED
            FlightEventType.GATE_CHANGE -> GATE_CHANGE
            FlightEventType.TERMINAL_CHANGE -> TERMINAL_CHANGE
            FlightEventType.CANCELLED -> CANCELLED
            FlightEventType.DIVERTED -> DIVERTED
            FlightEventType.BOARDING -> BOARDING
            FlightEventType.DEPARTED -> DEPARTED
            FlightEventType.LANDED -> LANDED
            FlightEventType.BAGGAGE_BELT -> BAGGAGE_BELT
            FlightEventType.AIRCRAFT_SWAP -> AIRCRAFT_SWAP
            FlightEventType.INBOUND_DELAYED -> INBOUND_DELAYED
            FlightEventType.INBOUND_DEPARTED -> INBOUND_DEPARTED
            FlightEventType.INBOUND_LANDED -> INBOUND_LANDED
        }
    }
}

/** Everything is on by default; this holds what the user switched off. */
data class NotificationSettings(val disabled: Set<NotificationKind> = emptySet()) {
    fun isOn(kind: NotificationKind): Boolean = kind !in disabled
    fun with(kind: NotificationKind, on: Boolean) = copy(disabled = if (on) disabled - kind else disabled + kind)
    fun withGroup(group: NotificationGroup, on: Boolean): NotificationSettings {
        val kinds = NotificationKind.entries.filter { it.group == group }.toSet()
        return copy(disabled = if (on) disabled - kinds else disabled + kinds)
    }
    val enabledCount: Int get() = NotificationKind.entries.count(::isOn)
}
