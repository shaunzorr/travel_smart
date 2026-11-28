package dev.waypoint.core.domain.diff

import dev.waypoint.core.common.time.Countdown
import dev.waypoint.core.common.time.TimeFormats
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightSnapshot
import dev.waypoint.core.model.InboundFlight
import java.time.Duration
import java.time.Instant

/** Human copy for events. Times are always shown in the relevant airport's local time. */
internal class EventMessages(private val snap: FlightSnapshot, config: DiffConfig) {
    private val label = snap.flightLabel
    private val fmt = TimeFormats(config.use24HourClock, config.locale)

    private fun dep(i: Instant) = fmt.clock(i, snap.originZone)
    private fun arr(i: Instant) = fmt.clock(i, snap.destinationZone)
    private fun terminalSuffix(t: String?) = if (t != null) ", Terminal $t" else ""

    fun cancelled() = "$label has been cancelled"

    fun diverted(to: String?) = if (to != null) "$label has been diverted to $to" else "$label has been diverted"

    fun boarding() = "$label is boarding" + snap.data.departureGate?.let { " at gate $it" }.orEmpty()

    fun gateAssigned(gate: String, terminal: String?) = "$label departs from gate $gate${terminalSuffix(terminal)}"

    fun gateChange(old: String, new: String, terminal: String?) =
        "Gate change: $label now departs from gate $new (was $old)${terminalSuffix(terminal)}"

    fun terminalChange(departure: Boolean, old: String, new: String) =
        if (departure) "$label now departs from Terminal $new (was $old)"
        else "$label now arrives at Terminal $new (was $old)"

    fun timing(type: FlightEventType, departure: Boolean, newTime: Instant, vsSchedule: Duration?): String {
        val clock = if (departure) dep(newTime) else arr(newTime)
        val verb = if (departure) "departs" else "lands"
        val mins = vsSchedule?.toMinutes() ?: 0
        val amount = vsSchedule?.let { Countdown.formatDuration(it) }
        return when {
            type == FlightEventType.DELAY && mins >= 1 -> "$label delayed $amount · now $verb $clock"
            type == FlightEventType.DELAY -> "$label now $verb $clock"
            mins >= 1 -> "$label delay reduced · now $verb $clock ($amount late)"
            mins <= -1 -> "$label now $verb $clock ($amount early)"
            else -> "$label back on time · $verb $clock"
        }
    }

    fun arrivalDelay(newArrival: Instant, vsSchedule: Duration?): String {
        val late = vsSchedule?.takeIf { it.toMinutes() >= 1 }?.let { " (${Countdown.formatDuration(it)} late)" }.orEmpty()
        return "$label still departs on time but now lands ${arr(newArrival)}$late"
    }

    fun departed(at: Instant?) = if (at != null) "$label departed at ${dep(at)}" else "$label has departed"

    fun landed(at: Instant?, terminal: String?, belt: String?): String {
        val base = if (at != null) "$label landed at ${arr(at)}" else "$label has landed"
        val t = terminal?.let { " · Terminal $it" }.orEmpty()
        val b = belt?.let { " · Bags on belt $it" }.orEmpty()
        return base + t + b
    }

    fun belt(belt: String) = "Bags for $label are on belt $belt"

    fun aircraftSwap(old: String, new: String) = "Aircraft change on $label: now $new (was $old)"

    private fun inboundPlace(inb: InboundFlight) = inb.originCity ?: inb.originCode

    fun inboundDeparted(inb: InboundFlight): String {
        val from = inboundPlace(inb)?.let { " from $it" }.orEmpty()
        return "Your aircraft ($label) has departed$from as ${inb.ident}"
    }

    fun inboundLanded(inb: InboundFlight) = "Your aircraft for $label has arrived (${inb.ident})"

    fun inboundDelayed(inb: InboundFlight, projectedDelayMinutes: Long): String {
        val running = inb.arrival.delay?.toMinutes()?.takeIf { it > 0 }
        val from = inboundPlace(inb)?.let { " out of $it" }.orEmpty()
        val lead = if (running != null) "Your aircraft is running $running min late$from."
        else "Your aircraft is arriving late$from."
        return "$lead $label departure likely delayed ~$projectedDelayMinutes min."
    }
}
