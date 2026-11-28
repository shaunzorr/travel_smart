package dev.waypoint.core.data.refresh

import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.InboundFlight

/**
 * Combines what we knew with a fresh provider result.
 *
 * - Schedule-only results update timetable fields and aircraft type and nothing else.
 * - Providers transiently drop gates/terminals/belts/tails; a known value is kept rather than
 *   blanked (the diff engine likewise never reports a disappearance as a change).
 * - The inbound is replaced only when freshly fetched; otherwise the previous one is kept if
 *   the provider still points at the same aircraft leg.
 */
internal object LiveDataMerge {

    fun merge(
        old: FlightLiveData,
        fresh: FlightLiveData,
        scheduleOnly: Boolean,
        freshInbound: InboundFlight?,
        inboundFetched: Boolean,
        inboundProviderFlightId: String?,
    ): FlightLiveData {
        if (scheduleOnly) {
            return old.copy(
                departure = old.departure.copy(scheduled = fresh.departure.scheduled ?: old.departure.scheduled),
                arrival = old.arrival.copy(scheduled = fresh.arrival.scheduled ?: old.arrival.scheduled),
                aircraftType = fresh.aircraftType ?: old.aircraftType,
            )
        }
        val inbound = when {
            inboundFetched -> freshInbound ?: old.inbound?.takeIf { it.providerFlightId == inboundProviderFlightId }
            inboundProviderFlightId != null && old.inbound?.providerFlightId == inboundProviderFlightId -> old.inbound
            inboundProviderFlightId == null -> old.inbound
            else -> null // aircraft swapped to a different inbound we haven't fetched yet
        }
        return fresh.copy(
            departureTerminal = fresh.departureTerminal ?: old.departureTerminal,
            departureGate = fresh.departureGate ?: old.departureGate,
            arrivalTerminal = fresh.arrivalTerminal ?: old.arrivalTerminal,
            arrivalGate = fresh.arrivalGate ?: old.arrivalGate,
            baggageBelt = fresh.baggageBelt ?: old.baggageBelt,
            aircraftType = fresh.aircraftType ?: old.aircraftType,
            registration = fresh.registration ?: old.registration,
            actualTakeoff = fresh.actualTakeoff ?: old.actualTakeoff,
            actualLanding = fresh.actualLanding ?: old.actualLanding,
            inbound = inbound,
        )
    }
}
