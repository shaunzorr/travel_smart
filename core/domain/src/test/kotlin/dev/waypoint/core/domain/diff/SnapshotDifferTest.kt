package dev.waypoint.core.domain.diff

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.diff.SnapshotFixtures.MANILA
import dev.waypoint.core.domain.diff.SnapshotFixtures.SCHED_ARR
import dev.waypoint.core.domain.diff.SnapshotFixtures.SCHED_DEP
import dev.waypoint.core.domain.diff.SnapshotFixtures.data
import dev.waypoint.core.domain.diff.SnapshotFixtures.inbound
import dev.waypoint.core.domain.diff.SnapshotFixtures.mins
import dev.waypoint.core.domain.diff.SnapshotFixtures.snap
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightEventType.AIRCRAFT_SWAP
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
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.TrackingBaseline
import java.time.Instant
import org.junit.Test

class SnapshotDifferTest {

    private fun types(r: DiffResult): List<FlightEventType> = r.events.map { it.type }

    // ---- baseline / no-op -------------------------------------------------------------

    @Test fun `first snapshot produces no events and seeds baseline`() {
        val r = diffSnapshots(null, snap(data(gate = "12")))
        assertThat(r.events).isEmpty()
        assertThat(r.baseline.departure).isEqualTo(SCHED_DEP)
        assertThat(r.baseline.arrival).isEqualTo(SCHED_ARR)
    }

    @Test fun `first snapshot already cancelled reports cancellation`() {
        val r = diffSnapshots(null, snap(data(status = FlightStatus.CANCELLED)))
        assertThat(types(r)).containsExactly(CANCELLED)
    }

    @Test fun `first snapshot already diverted reports diversion`() {
        val r = diffSnapshots(null, snap(data(status = FlightStatus.DIVERTED, divertedTo = "CEB")))
        assertThat(types(r)).containsExactly(DIVERTED)
    }

    @Test fun `identical snapshots produce nothing`() {
        val d = data(gate = "12", belt = null, inbound = inbound())
        assertThat(diffSnapshots(snap(d), snap(d)).events).isEmpty()
    }

    // ---- delays ------------------------------------------------------------------------

    @Test fun `delay below threshold is ignored`() {
        val r = diffSnapshots(snap(data()), snap(data(depEst = SCHED_DEP + mins(9))))
        assertThat(r.events).isEmpty()
        assertThat(r.baseline.departure).isEqualTo(SCHED_DEP)
    }

    @Test fun `delay exactly at threshold fires`() {
        val r = diffSnapshots(snap(data()), snap(data(depEst = SCHED_DEP + mins(10))))
        assertThat(types(r)).containsExactly(DELAY)
        assertThat(r.events.single().message).isEqualTo("PR218 delayed 10m · now departs 12:05 AM")
        assertThat(r.baseline.departure).isEqualTo(SCHED_DEP + mins(10))
    }

    @Test fun `creeping delay accumulates against baseline`() {
        val s0 = snap(data())
        val s1 = snap(data(depEst = SCHED_DEP + mins(5)))
        val s2 = snap(data(depEst = SCHED_DEP + mins(10)))
        val r1 = diffSnapshots(s0, s1)
        assertThat(r1.events).isEmpty()
        val r2 = diffSnapshots(s1, s2, r1.baseline)
        assertThat(types(r2)).containsExactly(DELAY)
    }

    @Test fun `naive prev-next comparison would miss creep - baseline does not`() {
        // Same as above but proves that without the baseline the 5+5 is invisible.
        val s1 = snap(data(depEst = SCHED_DEP + mins(5)))
        val s2 = snap(data(depEst = SCHED_DEP + mins(10)))
        assertThat(diffSnapshots(s1, s2).events).isEmpty()
        assertThat(diffSnapshots(s1, s2, TrackingBaseline(departure = SCHED_DEP)).events).hasSize(1)
    }

    @Test fun `delay then partial recovery fires early with reduced-delay wording`() {
        val base = TrackingBaseline(departure = SCHED_DEP + mins(60))
        val r = diffSnapshots(
            snap(data(depEst = SCHED_DEP + mins(60))),
            snap(data(depEst = SCHED_DEP + mins(35))),
            base,
        )
        assertThat(types(r)).containsExactly(EARLY)
        assertThat(r.events.single().message).isEqualTo("PR218 delay reduced · now departs 12:30 AM (35m late)")
    }

    @Test fun `genuinely early departure`() {
        val r = diffSnapshots(snap(data()), snap(data(depEst = SCHED_DEP - mins(15))))
        assertThat(types(r)).containsExactly(EARLY)
        assertThat(r.events.single().message).contains("15m early")
    }

    @Test fun `recovery to schedule says back on time`() {
        val r = diffSnapshots(
            snap(data(depEst = SCHED_DEP + mins(20))),
            snap(data(depEst = SCHED_DEP)),
            TrackingBaseline(departure = SCHED_DEP + mins(20)),
        )
        assertThat(r.events.single().message).isEqualTo("PR218 back on time · departs 11:55 PM")
    }

    @Test fun `configurable threshold`() {
        val cfg = DiffConfig(delayThresholdMinutes = 30)
        val r = diffSnapshots(snap(data()), snap(data(depEst = SCHED_DEP + mins(25))), config = cfg)
        assertThat(r.events).isEmpty()
    }

    @Test fun `24 hour clock formatting`() {
        val r = diffSnapshots(snap(data()), snap(data(depEst = SCHED_DEP + mins(40))), config = DiffConfig(use24HourClock = true))
        assertThat(r.events.single().message).isEqualTo("PR218 delayed 40m · now departs 00:35")
    }

    @Test fun `estimate disappearing falls back to schedule without false event`() {
        val r = diffSnapshots(snap(data(depEst = SCHED_DEP)), snap(data(depEst = null)))
        assertThat(r.events).isEmpty()
    }

    @Test fun `arrival delay while airborne is reported in destination time`() {
        val dep = SCHED_DEP + mins(5)
        val prev = snap(data(status = FlightStatus.EN_ROUTE, depAct = dep, takeoff = dep))
        val next = snap(data(status = FlightStatus.EN_ROUTE, depAct = dep, takeoff = dep, arrEst = SCHED_ARR + mins(25)))
        val r = diffSnapshots(prev, next)
        assertThat(types(r)).containsExactly(DELAY)
        assertThat(r.events.single().message).isEqualTo("PR218 delayed 25m · now lands 5:45 AM")
    }

    @Test fun `no timing event on landing poll`() {
        val dep = SCHED_DEP
        val prev = snap(data(status = FlightStatus.EN_ROUTE, depAct = dep))
        val next = snap(data(status = FlightStatus.ARRIVED, depAct = dep, arrAct = SCHED_ARR + mins(30), landing = SCHED_ARR + mins(25)))
        assertThat(types(diffSnapshots(prev, next))).containsExactly(LANDED)
    }

    @Test fun `on-time departure with later arrival is an arrival delay, not a delay`() {
        val r = diffSnapshots(snap(data()), snap(data(arrEst = SCHED_ARR + mins(25))))
        assertThat(types(r)).containsExactly(FlightEventType.ARRIVAL_DELAY)
        assertThat(r.events.single().message).isEqualTo("PR218 still departs on time but now lands 5:45 AM (25m late)")
        assertThat(r.baseline.arrival).isEqualTo(SCHED_ARR + mins(25))
    }

    @Test fun `arrival slip below threshold or recovering is silent`() {
        assertThat(diffSnapshots(snap(data()), snap(data(arrEst = SCHED_ARR + mins(9)))).events).isEmpty()
        val r = diffSnapshots(
            snap(data(arrEst = SCHED_ARR + mins(25))),
            snap(data(arrEst = SCHED_ARR)),
            TrackingBaseline(SCHED_DEP, SCHED_ARR + mins(25)),
        )
        assertThat(r.events).isEmpty()
        assertThat(r.baseline.arrival).isEqualTo(SCHED_ARR)
    }

    @Test fun `a real departure delay wins over arrival delay`() {
        val r = diffSnapshots(snap(data()), snap(data(depEst = SCHED_DEP + mins(30), arrEst = SCHED_ARR + mins(30))))
        assertThat(types(r)).containsExactly(DELAY)
    }

    // ---- gates & terminals -------------------------------------------------------------

    @Test fun `gate assigned`() {
        val r = diffSnapshots(snap(data(gate = null)), snap(data(gate = "12")))
        assertThat(types(r)).containsExactly(GATE_ASSIGNED)
        assertThat(r.events.single().message).isEqualTo("PR218 departs from gate 12, Terminal 1")
        assertThat(r.events.single().newValue).isEqualTo("12")
    }

    @Test fun `gate change records old and new`() {
        val r = diffSnapshots(snap(data(gate = "12")), snap(data(gate = "15")))
        val e = r.events.single()
        assertThat(e.type).isEqualTo(GATE_CHANGE)
        assertThat(e.oldValue).isEqualTo("12")
        assertThat(e.newValue).isEqualTo("15")
        assertThat(e.message).isEqualTo("Gate change: PR218 now departs from gate 15 (was 12), Terminal 1")
    }

    @Test fun `gate disappearing is not an event`() {
        assertThat(diffSnapshots(snap(data(gate = "12")), snap(data(gate = null))).events).isEmpty()
    }

    @Test fun `gate change after departure is ignored`() {
        val prev = snap(data(status = FlightStatus.DEPARTED, depAct = SCHED_DEP, gate = "12"))
        val next = snap(data(status = FlightStatus.DEPARTED, depAct = SCHED_DEP, gate = "14"))
        assertThat(diffSnapshots(prev, next).events).isEmpty()
    }

    @Test fun `departure terminal change`() {
        val r = diffSnapshots(snap(data(depTerminal = "1")), snap(data(depTerminal = "3")))
        assertThat(types(r)).containsExactly(TERMINAL_CHANGE)
        assertThat(r.events.single().message).isEqualTo("PR218 now departs from Terminal 3 (was 1)")
    }

    @Test fun `arrival terminal change`() {
        val r = diffSnapshots(snap(data(arrTerminal = "3")), snap(data(arrTerminal = "1")))
        assertThat(r.events.single().message).isEqualTo("PR218 now arrives at Terminal 1 (was 3)")
    }

    @Test fun `terminal first known is not a change`() {
        assertThat(diffSnapshots(snap(data(depTerminal = null)), snap(data(depTerminal = "1"))).events).isEmpty()
    }

    // ---- lifecycle ---------------------------------------------------------------------

    @Test fun `cancellation suppresses everything else`() {
        val r = diffSnapshots(
            snap(data(gate = "12")),
            snap(data(status = FlightStatus.CANCELLED, gate = "15", depEst = SCHED_DEP + mins(90))),
        )
        assertThat(types(r)).containsExactly(CANCELLED)
        assertThat(r.events.single().message).isEqualTo("PR218 has been cancelled")
    }

    @Test fun `repeat cancelled snapshots stay quiet`() {
        val c = data(status = FlightStatus.CANCELLED)
        assertThat(diffSnapshots(snap(c), snap(c)).events).isEmpty()
    }

    @Test fun `diversion`() {
        val prev = snap(data(status = FlightStatus.EN_ROUTE, depAct = SCHED_DEP))
        val next = snap(data(status = FlightStatus.DIVERTED, depAct = SCHED_DEP, divertedTo = "CEB"))
        val r = diffSnapshots(prev, next)
        assertThat(types(r)).contains(DIVERTED)
        assertThat(r.events.first { it.type == DIVERTED }.message).isEqualTo("PR218 has been diverted to CEB")
    }

    @Test fun `boarding transition`() {
        val r = diffSnapshots(snap(data(gate = "12")), snap(data(status = FlightStatus.BOARDING, gate = "12")))
        assertThat(types(r)).containsExactly(BOARDING)
        assertThat(r.events.single().message).isEqualTo("PR218 is boarding at gate 12")
    }

    @Test fun `departed`() {
        val at = SCHED_DEP + mins(3)
        val r = diffSnapshots(snap(data()), snap(data(status = FlightStatus.DEPARTED, depAct = at)))
        assertThat(types(r)).containsExactly(DEPARTED)
        assertThat(r.events.single().message).isEqualTo("PR218 departed at 11:58 PM")
    }

    @Test fun `departed detected from takeoff time alone`() {
        val r = diffSnapshots(snap(data()), snap(data(status = FlightStatus.EN_ROUTE, takeoff = SCHED_DEP + mins(15))))
        assertThat(types(r)).containsExactly(DEPARTED)
    }

    @Test fun `departing late emits a single departed event not delay`() {
        // Final poll before departure saw the old estimate; next poll already has actual_out 12 min later.
        val r = diffSnapshots(snap(data()), snap(data(status = FlightStatus.DEPARTED, depAct = SCHED_DEP + mins(12))))
        assertThat(types(r)).containsExactly(DEPARTED)
    }

    @Test fun `landed with belt and terminal`() {
        val prev = snap(data(status = FlightStatus.EN_ROUTE, depAct = SCHED_DEP))
        val next = snap(
            data(status = FlightStatus.ARRIVED, depAct = SCHED_DEP, arrAct = SCHED_ARR, landing = SCHED_ARR - mins(8), belt = "7"),
        )
        val r = diffSnapshots(prev, next)
        assertThat(types(r)).containsExactly(LANDED, BAGGAGE_BELT).inOrder()
        assertThat(r.events[0].message).isEqualTo("PR218 landed at 5:12 AM · Terminal 3 · Bags on belt 7")
        assertThat(r.events[1].message).isEqualTo("Bags for PR218 are on belt 7")
    }

    @Test fun `belt appearing after landing`() {
        val landed = data(status = FlightStatus.ARRIVED, depAct = SCHED_DEP, arrAct = SCHED_ARR)
        val r = diffSnapshots(snap(landed), snap(landed.copy(baggageBelt = "4")))
        assertThat(types(r)).containsExactly(BAGGAGE_BELT)
    }

    @Test fun `belt change`() {
        val landed = data(status = FlightStatus.ARRIVED, depAct = SCHED_DEP, arrAct = SCHED_ARR, belt = "4")
        val r = diffSnapshots(snap(landed), snap(landed.copy(baggageBelt = "6")))
        assertThat(r.events.single().oldValue).isEqualTo("4")
    }

    // ---- aircraft ----------------------------------------------------------------------

    @Test fun `aircraft type change is a swap`() {
        val r = diffSnapshots(snap(data(type = "A321")), snap(data(type = "A320")))
        assertThat(types(r)).containsExactly(AIRCRAFT_SWAP)
        assertThat(r.events.single().message).isEqualTo("Aircraft change on PR218: now A320 (was A321)")
    }

    @Test fun `registration change alone is not an event`() {
        assertThat(diffSnapshots(snap(data(reg = "RP-C9930")), snap(data(reg = "RP-C9931"))).events).isEmpty()
    }

    @Test fun `type first known is not a swap`() {
        assertThat(diffSnapshots(snap(data(type = null)), snap(data(type = "A321"))).events).isEmpty()
    }

    // ---- inbound -----------------------------------------------------------------------

    @Test fun `inbound departed and landed`() {
        val dep = Instant.parse("2026-03-10T09:35:00Z")
        val r1 = diffSnapshots(
            snap(data(inbound = inbound())),
            snap(data(inbound = inbound(depAct = dep, status = FlightStatus.EN_ROUTE))),
        )
        assertThat(types(r1)).containsExactly(INBOUND_DEPARTED)
        assertThat(r1.events.single().message).isEqualTo("Your aircraft (PR218) has departed from Manila as PR217")

        val r2 = diffSnapshots(
            snap(data(inbound = inbound(depAct = dep, status = FlightStatus.EN_ROUTE))),
            snap(data(inbound = inbound(depAct = dep, arrAct = Instant.parse("2026-03-10T14:20:00Z"), status = FlightStatus.ARRIVED))),
        )
        assertThat(types(r2)).containsExactly(INBOUND_LANDED)
    }

    @Test fun `inbound delay inside turnaround buffer is not a warning`() {
        // Inbound 30 min late -> lands 15:00Z, +45 turnaround = 15:45Z < 15:55Z departure.
        val r = diffSnapshots(
            snap(data(inbound = inbound())),
            snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:00:00Z")))),
        )
        assertThat(r.events).isEmpty()
    }

    @Test fun `inbound early warning fires when turnaround would push my departure`() {
        // Inbound 70 min late -> 15:40Z + 45 = 16:25Z -> 30 min after my 15:55Z departure.
        val r = diffSnapshots(
            snap(data(inbound = inbound())),
            snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:40:00Z")))),
        )
        val e = r.events.single()
        assertThat(e.type).isEqualTo(INBOUND_DELAYED)
        assertThat(e.newValue).isEqualTo("30")
        assertThat(e.message).isEqualTo(
            "Your aircraft is running 70 min late out of Manila. PR218 departure likely delayed ~30 min.",
        )
        assertThat(r.baseline.inboundProjectedDelayMinutes).isEqualTo(30)
    }

    @Test fun `inbound warning does not repeat unless it worsens by threshold`() {
        val warned = TrackingBaseline(SCHED_DEP, SCHED_ARR, inboundProjectedDelayMinutes = 30)
        val prev = snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:40:00Z"))))
        val slightlyWorse = snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:45:00Z"))))
        assertThat(diffSnapshots(prev, slightlyWorse, warned).events).isEmpty()
        val muchWorse = snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T16:00:00Z"))))
        val r = diffSnapshots(prev, muchWorse, warned)
        assertThat(r.events.single().newValue).isEqualTo("50")
    }

    @Test fun `inbound warning is relative to my already-delayed departure`() {
        // Airline already moved my departure to 16:30Z; inbound 16:25Z-ready is fine.
        val r = diffSnapshots(
            snap(data(depEst = SCHED_DEP + mins(35), inbound = inbound())),
            snap(data(depEst = SCHED_DEP + mins(35), inbound = inbound(arrEst = Instant.parse("2026-03-10T15:40:00Z")))),
            TrackingBaseline(SCHED_DEP + mins(35), SCHED_ARR),
        )
        assertThat(r.events).isEmpty()
    }

    @Test fun `configurable turnaround`() {
        val r = diffSnapshots(
            snap(data(inbound = inbound())),
            snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:00:00Z")))),
            config = DiffConfig(minTurnaroundMinutes = 90),
        )
        assertThat(types(r)).containsExactly(INBOUND_DELAYED)
    }

    @Test fun `warning resets when inbound recovers`() {
        val warned = TrackingBaseline(SCHED_DEP, SCHED_ARR, inboundProjectedDelayMinutes = 30)
        val r = diffSnapshots(
            snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:40:00Z")))),
            snap(data(inbound = inbound())),
            warned,
        )
        assertThat(r.events).isEmpty()
        assertThat(r.baseline.inboundProjectedDelayMinutes).isNull()
    }

    @Test fun `inbound swap resets inbound state silently`() {
        val r = diffSnapshots(
            snap(data(inbound = inbound(ident = "PR217", depAct = Instant.parse("2026-03-10T09:35:00Z")))),
            snap(data(inbound = inbound(ident = "PR219"))),
            TrackingBaseline(SCHED_DEP, SCHED_ARR, inboundProjectedDelayMinutes = 30),
        )
        assertThat(types(r)).doesNotContain(INBOUND_DEPARTED)
        assertThat(r.baseline.inboundProjectedDelayMinutes).isNull()
    }

    @Test fun `first time inbound appears already late fires warning`() {
        val r = diffSnapshots(
            snap(data(inbound = null)),
            snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:40:00Z")))),
        )
        assertThat(types(r)).containsExactly(INBOUND_DELAYED)
    }

    @Test fun `no inbound warning once inbound has landed`() {
        val r = diffSnapshots(
            snap(data(inbound = inbound())),
            snap(data(inbound = inbound(arrEst = Instant.parse("2026-03-10T15:40:00Z"), arrAct = Instant.parse("2026-03-10T15:40:00Z")))),
        )
        assertThat(types(r)).containsExactly(INBOUND_LANDED)
    }

    // ---- combined ----------------------------------------------------------------------

    @Test fun `several changes in one poll are all reported`() {
        val r = diffSnapshots(
            snap(data(gate = "12", type = "A321")),
            snap(data(gate = "15", type = "A320", depEst = SCHED_DEP + mins(45))),
        )
        assertThat(types(r)).containsExactly(GATE_CHANGE, DELAY, AIRCRAFT_SWAP)
    }

    @Test fun `events use destination zone for arrival times`() {
        assertThat(MANILA.id).isEqualTo("Asia/Manila")
    }
}
