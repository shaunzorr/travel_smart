package dev.waypoint.core.domain.diff

import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightEventType.AIRCRAFT_SWAP
import dev.waypoint.core.model.FlightEventType.ARRIVAL_DELAY
import dev.waypoint.core.model.FlightEventType.BAGGAGE_BELT
import dev.waypoint.core.model.FlightEventType.BOARDING
import dev.waypoint.core.model.FlightEventType.CANCELLED
import dev.waypoint.core.model.FlightEventType.DELAY
import dev.waypoint.core.model.FlightEventType.DEPARTED
import dev.waypoint.core.model.FlightEventType.DIVERTED
import dev.waypoint.core.model.FlightEventType.EARLY
import dev.waypoint.core.model.FlightEventType.GATE_ASSIGNED
import dev.waypoint.core.model.FlightEventType.GATE_CHANGE
import dev.waypoint.core.model.FlightEventType.INBOUND_DELAYED
import dev.waypoint.core.model.FlightEventType.INBOUND_DEPARTED
import dev.waypoint.core.model.FlightEventType.INBOUND_LANDED
import dev.waypoint.core.model.FlightEventType.LANDED
import dev.waypoint.core.model.FlightEventType.TERMINAL_CHANGE
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightSnapshot
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.TrackingBaseline
import java.time.Duration
import java.time.Instant

/**
 * Derives user-facing events from two consecutive snapshots of the same flight.
 *
 * Pure: no clock, no I/O. Rules:
 * - The first snapshot ([prev] == null) is a baseline and only reports CANCELLED/DIVERTED.
 * - Once a flight is cancelled nothing else is reported.
 * - Timing (DELAY/EARLY) compares against [baseline] — what the user was last told — so slow
 *   creep accumulates. Before departure the departure estimate is tracked, after departure
 *   the arrival estimate.
 * - Empty values never overwrite known ones as "changes" (providers drop fields transiently).
 * - Registration changes alone are normal tail assignment and are not events; a type change is.
 */
fun diffSnapshots(
    prev: FlightSnapshot?,
    next: FlightSnapshot,
    baseline: TrackingBaseline = baselineFrom(prev),
    config: DiffConfig = DiffConfig(),
): DiffResult = SnapshotDiffer(config).diff(prev, next, baseline)

/** The baseline implied by a snapshot, used when no persisted baseline exists. */
fun baselineFrom(snapshot: FlightSnapshot?): TrackingBaseline =
    if (snapshot == null) {
        TrackingBaseline()
    } else {
        TrackingBaseline(departure = snapshot.data.departure.best, arrival = snapshot.data.arrival.best)
    }

internal class SnapshotDiffer(private val config: DiffConfig) {

    private val threshold: Duration = Duration.ofMinutes(config.delayThresholdMinutes)

    fun diff(prevSnap: FlightSnapshot?, nextSnap: FlightSnapshot, baseline: TrackingBaseline): DiffResult {
        val msg = EventMessages(nextSnap, config)
        val next = nextSnap.data
        val events = mutableListOf<DetectedEvent>()

        if (prevSnap == null) {
            if (next.isCancelled) events += cancelled(msg)
            else if (next.isDiverted) events += diverted(null, next, msg)
            return DiffResult(events, seedBaseline(baseline, next))
        }
        val prev = prevSnap.data

        if (next.isCancelled) {
            if (!prev.isCancelled) events += cancelled(msg)
            return DiffResult(events, baseline)
        }
        if (next.isDiverted && !prev.isDiverted) events += diverted(prev, next, msg)

        if (next.status == FlightStatus.BOARDING && prev.status != FlightStatus.BOARDING) {
            events += DetectedEvent(BOARDING, prev.status.name, next.status.name, msg.boarding())
        }

        events += gateAndTerminal(prev, next, msg)

        var newBaseline = baseline
        val timing = timing(prev, next, baseline, msg)
        events += timing.first
        newBaseline = timing.second

        if (!prev.hasDeparted && next.hasDeparted) {
            val at = next.departure.actual ?: next.actualTakeoff
            events += DetectedEvent(DEPARTED, null, at?.toString(), msg.departed(at))
        }
        if (!prev.hasLanded && next.hasLanded) {
            val at = next.actualLanding ?: next.arrival.actual
            events += DetectedEvent(LANDED, null, at?.toString(), msg.landed(at, next.arrivalTerminal, next.baggageBelt))
        }

        val belt = next.baggageBelt
        if (belt != null && belt != prev.baggageBelt) {
            events += DetectedEvent(BAGGAGE_BELT, prev.baggageBelt, belt, msg.belt(belt))
        }

        val newType = next.aircraftType
        val oldType = prev.aircraftType
        if (newType != null && oldType != null && newType != oldType) {
            events += DetectedEvent(AIRCRAFT_SWAP, oldType, newType, msg.aircraftSwap(oldType, newType))
        }

        val inbound = inbound(prev, next, newBaseline, msg)
        events += inbound.first
        newBaseline = inbound.second

        return DiffResult(events, newBaseline)
    }

    private fun seedBaseline(current: TrackingBaseline, next: FlightLiveData) = current.copy(
        departure = current.departure ?: next.departure.best,
        arrival = current.arrival ?: next.arrival.best,
    )

    private fun cancelled(msg: EventMessages) = DetectedEvent(CANCELLED, null, FlightStatus.CANCELLED.name, msg.cancelled())

    private fun diverted(prev: FlightLiveData?, next: FlightLiveData, msg: EventMessages) =
        DetectedEvent(DIVERTED, prev?.divertedTo, next.divertedTo, msg.diverted(next.divertedTo))

    private fun gateAndTerminal(prev: FlightLiveData, next: FlightLiveData, msg: EventMessages): List<DetectedEvent> {
        val out = mutableListOf<DetectedEvent>()
        val oldGate = prev.departureGate
        val newGate = next.departureGate
        if (!next.hasDeparted && newGate != null && newGate != oldGate) {
            out += if (oldGate == null) {
                DetectedEvent(GATE_ASSIGNED, null, newGate, msg.gateAssigned(newGate, next.departureTerminal))
            } else {
                DetectedEvent(GATE_CHANGE, oldGate, newGate, msg.gateChange(oldGate, newGate, next.departureTerminal))
            }
        }
        val oldDepT = prev.departureTerminal
        val newDepT = next.departureTerminal
        if (!next.hasDeparted && oldDepT != null && newDepT != null && oldDepT != newDepT) {
            out += DetectedEvent(TERMINAL_CHANGE, oldDepT, newDepT, msg.terminalChange(departure = true, oldDepT, newDepT))
        }
        val oldArrT = prev.arrivalTerminal
        val newArrT = next.arrivalTerminal
        if (oldArrT != null && newArrT != null && oldArrT != newArrT) {
            out += DetectedEvent(TERMINAL_CHANGE, oldArrT, newArrT, msg.terminalChange(departure = false, oldArrT, newArrT))
        }
        return out
    }

    private fun timing(
        prev: FlightLiveData,
        next: FlightLiveData,
        baseline: TrackingBaseline,
        msg: EventMessages,
    ): Pair<List<DetectedEvent>, TrackingBaseline> {
        if (!next.hasDeparted) {
            // Gate-departure estimate before the aircraft leaves.
            val announced = baseline.departure ?: prev.departure.best
            val current = next.departure.best ?: return emptyList<DetectedEvent>() to baseline
            if (announced == null) return emptyList<DetectedEvent>() to baseline.copy(departure = current)
            val change = Duration.between(announced, current)
            val event = timingEvent(change, announced, current, next.departure.delay, departure = true, msg)
                ?: return arrivalOnlyDelay(prev, next, baseline, msg)
            return listOf(event) to baseline.copy(departure = current, arrival = next.arrival.best ?: baseline.arrival)
        }
        // Airborne: only the arrival estimate matters. Never report a delay on the poll
        // that also reports DEPARTED for the departure side.
        val announced = baseline.arrival ?: prev.arrival.best
        val current = next.arrival.best ?: return emptyList<DetectedEvent>() to baseline
        // Once landed, LANDED carries the time; a final estimate-vs-actual delta is noise.
        if (next.hasLanded) return emptyList<DetectedEvent>() to baseline.copy(arrival = current)
        if (announced == null) return emptyList<DetectedEvent>() to baseline.copy(arrival = current)
        val change = Duration.between(announced, current)
        val event = timingEvent(change, announced, current, next.arrival.delay, departure = false, msg)
            ?: return emptyList<DetectedEvent>() to baseline.copy(departure = next.departure.best ?: baseline.departure)
        return listOf(event) to baseline.copy(arrival = current, departure = next.departure.best ?: baseline.departure)
    }

    /**
     * Departure unchanged but the arrival estimate slipped by >= threshold: a different flag from
     * DELAY, since the user still needs to be at the gate on time.
     */
    private fun arrivalOnlyDelay(
        prev: FlightLiveData,
        next: FlightLiveData,
        baseline: TrackingBaseline,
        msg: EventMessages,
    ): Pair<List<DetectedEvent>, TrackingBaseline> {
        val announced = baseline.arrival ?: prev.arrival.best
        val current = next.arrival.best ?: return emptyList<DetectedEvent>() to baseline
        if (announced == null) return emptyList<DetectedEvent>() to baseline.copy(arrival = current)
        val change = Duration.between(announced, current)
        return when {
            change >= threshold -> listOf(
                DetectedEvent(ARRIVAL_DELAY, announced.toString(), current.toString(), msg.arrivalDelay(current, next.arrival.delay)),
            ) to baseline.copy(arrival = current)
            // Recovering arrival estimates update silently (no good-news spam before departure).
            change <= threshold.negated() -> emptyList<DetectedEvent>() to baseline.copy(arrival = current)
            else -> emptyList<DetectedEvent>() to baseline
        }
    }

    private fun timingEvent(
        change: Duration,
        old: Instant,
        new: Instant,
        delayVsSchedule: Duration?,
        departure: Boolean,
        msg: EventMessages,
    ): DetectedEvent? {
        val type: FlightEventType = when {
            change >= threshold -> DELAY
            change <= threshold.negated() -> EARLY
            else -> return null
        }
        return DetectedEvent(type, old.toString(), new.toString(), msg.timing(type, departure, new, delayVsSchedule))
    }

    private fun inbound(
        prev: FlightLiveData,
        next: FlightLiveData,
        baseline: TrackingBaseline,
        msg: EventMessages,
    ): Pair<List<DetectedEvent>, TrackingBaseline> {
        val inb = next.inbound ?: return emptyList<DetectedEvent>() to baseline
        val prevInb = prev.inbound?.takeIf { it.ident == inb.ident }
        val out = mutableListOf<DetectedEvent>()

        if (prevInb != null && !prevInb.hasDeparted && inb.hasDeparted) {
            out += DetectedEvent(INBOUND_DEPARTED, null, inb.departure.actual?.toString(), msg.inboundDeparted(inb))
        }
        if (prevInb != null && !prevInb.hasLanded && inb.hasLanded) {
            out += DetectedEvent(INBOUND_LANDED, null, inb.arrival.actual?.toString(), msg.inboundLanded(inb))
        }

        // Early warning: will the aircraft be on the ground long enough before my departure?
        var newBaseline = if (prevInb == null) baseline.copy(inboundProjectedDelayMinutes = null) else baseline
        val inboundEta = inb.arrival.best
        val myDeparture = next.departure.best
        if (!next.hasDeparted && !inb.hasLanded && inboundEta != null && myDeparture != null) {
            val readyAt = inboundEta.plus(Duration.ofMinutes(config.minTurnaroundMinutes))
            val projectedDelay = Duration.between(myDeparture, readyAt).toMinutes()
            val announced = newBaseline.inboundProjectedDelayMinutes
            when {
                projectedDelay > 0 && (announced == null || projectedDelay - announced >= config.delayThresholdMinutes) -> {
                    out += DetectedEvent(
                        INBOUND_DELAYED,
                        announced?.toString(),
                        projectedDelay.toString(),
                        msg.inboundDelayed(inb, projectedDelay),
                    )
                    newBaseline = newBaseline.copy(inboundProjectedDelayMinutes = projectedDelay)
                }
                projectedDelay <= 0 && announced != null ->
                    newBaseline = newBaseline.copy(inboundProjectedDelayMinutes = null)
            }
        }
        return out to newBaseline
    }
}
