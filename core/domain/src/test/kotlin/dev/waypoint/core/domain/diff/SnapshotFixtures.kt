package dev.waypoint.core.domain.diff

import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightSnapshot
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.InboundFlight
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** PR218 PER → MNL, sched 23:55 Perth (15:55Z) → 05:20 Manila (21:20Z). Perth & Manila are both UTC+8. */
object SnapshotFixtures {
    val PERTH: ZoneId = ZoneId.of("Australia/Perth")
    val MANILA: ZoneId = ZoneId.of("Asia/Manila")
    val SCHED_DEP: Instant = Instant.parse("2026-03-10T15:55:00Z")
    val SCHED_ARR: Instant = Instant.parse("2026-03-10T21:20:00Z")
    val POLL: Instant = Instant.parse("2026-03-10T10:00:00Z")

    fun mins(m: Long): Duration = Duration.ofMinutes(m)

    fun data(
        status: FlightStatus = FlightStatus.SCHEDULED,
        depEst: Instant? = SCHED_DEP,
        depAct: Instant? = null,
        arrEst: Instant? = SCHED_ARR,
        arrAct: Instant? = null,
        takeoff: Instant? = null,
        landing: Instant? = null,
        depTerminal: String? = "1",
        gate: String? = null,
        arrTerminal: String? = "3",
        belt: String? = null,
        type: String? = "A321",
        reg: String? = "RP-C9930",
        divertedTo: String? = null,
        inbound: InboundFlight? = null,
    ) = FlightLiveData(
        status = status,
        departure = EventTimes(SCHED_DEP, depEst, depAct),
        arrival = EventTimes(SCHED_ARR, arrEst, arrAct),
        actualTakeoff = takeoff,
        actualLanding = landing,
        departureTerminal = depTerminal,
        departureGate = gate,
        arrivalTerminal = arrTerminal,
        arrivalGate = null,
        baggageBelt = belt,
        aircraftType = type,
        registration = reg,
        divertedTo = divertedTo,
        inbound = inbound,
    )

    fun snap(data: FlightLiveData, at: Instant = POLL) = FlightSnapshot(
        flightId = 1,
        polledAt = at,
        providerId = "test",
        data = data,
        flightLabel = "PR218",
        originZone = PERTH,
        destinationZone = MANILA,
    )

    /** Inbound MNL → PER arriving 14:30Z (22:30 Perth), 85 min before my 15:55Z departure. */
    fun inbound(
        arrEst: Instant? = Instant.parse("2026-03-10T14:30:00Z"),
        arrSched: Instant = Instant.parse("2026-03-10T14:30:00Z"),
        depAct: Instant? = null,
        arrAct: Instant? = null,
        status: FlightStatus = FlightStatus.SCHEDULED,
        ident: String = "PR217",
    ) = InboundFlight(
        ident = ident,
        providerFlightId = "PAL217-1",
        originCode = "MNL",
        originCity = "Manila",
        status = status,
        departure = EventTimes(Instant.parse("2026-03-10T09:30:00Z"), actual = depAct),
        arrival = EventTimes(arrSched, arrEst, arrAct),
    )
}
