package dev.waypoint.core.domain.polling

import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.model.Flight
import java.time.Duration
import java.time.Instant

/** How the next poll for a flight should be executed. */
enum class PollMode {
    /** WorkManager one-off job at [PollDecision.at]. */
    SCHEDULED,

    /** Inside the pre-departure foreground service, every [PollDecision.interval]. */
    LIVE,

    /** Post-landing catch-up: run once at/after [PollDecision.at] when connectivity exists. */
    CATCH_UP,

    /** Nothing further to do for this flight. */
    NONE,
}

/** Which kind of provider data the poll needs. */
enum class PollData { SCHEDULE, LIVE_STATUS }

data class PollDecision(
    val phase: PollPhase,
    val mode: PollMode,
    val at: Instant?,
    val interval: Duration?,
    val data: PollData = PollData.LIVE_STATUS,
    val includeInbound: Boolean = false,
) {
    companion object {
        val DONE = PollDecision(PollPhase.DONE, PollMode.NONE, at = null, interval = null)
    }
}

/** The subset of a flight the planner needs; keeps the planner independent of storage. */
data class TrackingState(
    val scheduledDeparture: Instant,
    val expectedDeparture: Instant,
    val expectedArrival: Instant,
    val departed: Boolean,
    val landed: Boolean,
    val cancelled: Boolean,
    val baggageBeltKnown: Boolean,
    /** The inbound leg has already landed, so polling it again is wasted money. */
    val inboundLanded: Boolean,
    val lastPolledAt: Instant?,
    val catchUpPolledAt: Instant?,
    val isManualEntry: Boolean = false,
) {
    companion object {
        fun of(flight: Flight): TrackingState? {
            if (flight.isHistorical || flight.ident == null) return null
            val live = flight.live
            val schedDep = live.departure.scheduled ?: return null
            val expDep = live.departure.best ?: schedDep
            val expArr = live.arrival.best ?: live.arrival.scheduled ?: expDep.plus(Duration.ofHours(2))
            return TrackingState(
                scheduledDeparture = schedDep,
                expectedDeparture = expDep,
                expectedArrival = expArr,
                departed = live.hasDeparted || flight.manualTakeoffAt != null,
                landed = live.hasLanded,
                cancelled = live.isCancelled,
                baggageBeltKnown = live.baggageBelt != null,
                inboundLanded = live.inbound?.hasLanded == true,
                lastPolledAt = flight.lastPolledAt,
                catchUpPolledAt = flight.catchUpPolledAt,
                isManualEntry = flight.isManualEntry && flight.providerRefs.providerFlightId == null,
            )
        }
    }
}

/**
 * Pure adaptive-polling rules (see [PollingTable]).
 *
 * The inbound aircraft is polled on the same cadence from 24 h out until it lands (no point
 * after). Budget: CONSERVE doubles every interval; EXHAUSTED stops everything except a single
 * post-landing catch-up.
 */
object PollingPlanner {

    fun decide(state: TrackingState, now: Instant, budget: BudgetLevel): PollDecision {
        if (state.cancelled) return PollDecision.DONE

        val liveEnd = state.expectedDeparture.plus(PollingTable.MAX_GROUND_WAIT)
        val assumeDeparted = state.departed || now.isAfter(liveEnd)
        val holding = now.isAfter(state.expectedDeparture.plus(PollingTable.LIVE_GRACE_AFTER_DEPARTURE))

        // After landing (reported, or expected arrival time has passed).
        if (state.landed || (assumeDeparted && !now.isBefore(state.expectedArrival))) {
            return postLanding(state, now, budget)
        }

        // Airborne: nothing useful to poll (no connectivity on board); wait for the catch-up.
        if (assumeDeparted) {
            return PollDecision(PollPhase.AIRBORNE, PollMode.CATCH_UP, at = state.expectedArrival, interval = null)
        }

        if (budget == BudgetLevel.EXHAUSTED) {
            return PollDecision(PollPhase.AIRBORNE, PollMode.CATCH_UP, at = state.expectedArrival, interval = null)
        }

        val timeToDeparture = Duration.between(now, state.expectedDeparture)
        val row = PollingTable.rowFor(timeToDeparture)
        val baseInterval = if (holding) PollingTable.GROUND_WAIT_INTERVAL else row.interval
        val interval = if (budget == BudgetLevel.CONSERVE) baseInterval.multipliedBy(PollingTable.CONSERVE_MULTIPLIER) else baseInterval

        val dueByInterval = state.lastPolledAt?.plus(interval) ?: now
        // Don't sleep through the start of the next (denser) phase.
        val nextRowStart = PollingTable.nextRowStart(row)?.let { state.expectedDeparture.minus(it) }
        var at = if (nextRowStart != null && nextRowStart.isBefore(dueByInterval)) nextRowStart else dueByInterval
        if (at.isBefore(now)) at = now
        val minAt = state.lastPolledAt?.plus(PollingTable.MIN_SPACING)
        if (minAt != null && at.isBefore(minAt)) at = minAt

        // Manual entries never matched a schedule; only retry once live data can exist.
        val liveHorizonStart = state.expectedDeparture.minus(PollingTable.LIVE_DATA_HORIZON)
        if (state.isManualEntry && at.isBefore(liveHorizonStart)) at = liveHorizonStart

        val ttdAtPoll = Duration.between(at, state.expectedDeparture)
        val phaseAtPoll = PollingTable.rowFor(ttdAtPoll).phase
        val data = if (ttdAtPoll > PollingTable.LIVE_DATA_HORIZON) PollData.SCHEDULE else PollData.LIVE_STATUS
        val inbound = data == PollData.LIVE_STATUS &&
            ttdAtPoll <= PollingTable.INBOUND_TRACKING_STARTS &&
            !state.inboundLanded

        return PollDecision(
            phase = phaseAtPoll,
            mode = if (phaseAtPoll == PollPhase.LIVE) PollMode.LIVE else PollMode.SCHEDULED,
            at = at,
            interval = if (phaseAtPoll == PollPhase.LIVE && !holding) liveInterval(budget) else interval,
            data = data,
            includeInbound = inbound,
        )
    }

    fun liveInterval(budget: BudgetLevel): Duration {
        val base = PollingTable.rows.first { it.phase == PollPhase.LIVE }.interval
        return if (budget == BudgetLevel.CONSERVE) base.multipliedBy(PollingTable.CONSERVE_MULTIPLIER) else base
    }

    private fun postLanding(state: TrackingState, now: Instant, budget: BudgetLevel): PollDecision {
        val catchUp = state.catchUpPolledAt
        if (catchUp == null) {
            var at = if (now.isBefore(state.expectedArrival)) state.expectedArrival else now
            // A catch-up that didn't confirm landing retries, but not in a tight loop.
            val retryAt = state.lastPolledAt?.plus(PollingTable.CATCH_UP_RETRY)
            if (retryAt != null && !state.lastPolledAt.isBefore(state.expectedArrival) && at.isBefore(retryAt)) at = retryAt
            return PollDecision(PollPhase.POST_LANDING, PollMode.CATCH_UP, at = at, interval = null)
        }
        if (state.baggageBeltKnown || budget == BudgetLevel.EXHAUSTED) return PollDecision.DONE
        val windowEnd = catchUp.plus(PollingTable.BELT_POLL_WINDOW)
        val next = (state.lastPolledAt ?: catchUp).plus(PollingTable.BELT_POLL_INTERVAL)
        if (next.isAfter(windowEnd)) return PollDecision.DONE
        return PollDecision(
            PollPhase.POST_LANDING,
            PollMode.SCHEDULED,
            at = if (next.isBefore(now)) now else next,
            interval = PollingTable.BELT_POLL_INTERVAL,
        )
    }

    /** App-open / foreground refresh rule. */
    fun shouldPollOnAppOpen(state: TrackingState, now: Instant, budget: BudgetLevel): Boolean {
        if (budget == BudgetLevel.EXHAUSTED) return false
        val decision = decide(state, now, budget)
        if (decision.mode == PollMode.NONE) return false
        // Opening the app is for live news (gate, delay). Flights still on schedule data (> 48 h out)
        // wait for their weekly/daily check: refreshing them on every open was most of a $16 bill.
        if (decision.data == PollData.SCHEDULE) return false
        val last = state.lastPolledAt ?: return true
        return Duration.between(last, now) > PollingTable.APP_OPEN_MIN_AGE
    }

    /** Pull-to-refresh: always honoured unless the budget is gone or a poll just happened. */
    fun shouldHonourManualRefresh(state: TrackingState, now: Instant, budget: BudgetLevel): Boolean {
        if (budget == BudgetLevel.EXHAUSTED) return false
        val last = state.lastPolledAt ?: return true
        return Duration.between(last, now) >= PollingTable.MANUAL_REFRESH_MIN_AGE
    }
}
