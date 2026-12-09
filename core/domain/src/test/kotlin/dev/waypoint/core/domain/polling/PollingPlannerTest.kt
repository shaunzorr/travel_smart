package dev.waypoint.core.domain.polling

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.domain.budget.BudgetLevel.CONSERVE
import dev.waypoint.core.domain.budget.BudgetLevel.EXHAUSTED
import dev.waypoint.core.domain.budget.BudgetLevel.NORMAL
import java.time.Duration
import java.time.Instant
import org.junit.Test

class PollingPlannerTest {

    private val dep = Instant.parse("2026-03-10T15:55:00Z")
    private val arr = Instant.parse("2026-03-10T21:20:00Z")

    private fun h(x: Long) = Duration.ofHours(x)
    private fun m(x: Long) = Duration.ofMinutes(x)

    private fun state(
        lastPolled: Instant? = null,
        expectedDep: Instant = dep,
        departed: Boolean = false,
        landed: Boolean = false,
        cancelled: Boolean = false,
        belt: Boolean = false,
        inboundLanded: Boolean = false,
        catchUp: Instant? = null,
        manual: Boolean = false,
    ) = TrackingState(
        scheduledDeparture = dep,
        expectedDeparture = expectedDep,
        expectedArrival = arr,
        departed = departed,
        landed = landed,
        cancelled = cancelled,
        baggageBeltKnown = belt,
        inboundLanded = inboundLanded,
        lastPolledAt = lastPolled,
        catchUpPolledAt = catchUp,
        isManualEntry = manual,
    )

    private fun decide(s: TrackingState, now: Instant, b: BudgetLevel = NORMAL) = PollingPlanner.decide(s, now, b)

    @Test fun `table rows match the brief`() {
        assertThat(PollingTable.rowFor(Duration.ofDays(10)).interval).isEqualTo(Duration.ofDays(7))
        assertThat(PollingTable.rowFor(Duration.ofDays(7)).interval).isEqualTo(h(24))
        assertThat(PollingTable.rowFor(h(30)).interval).isEqualTo(h(24))
        assertThat(PollingTable.rowFor(h(24)).interval).isEqualTo(h(1))
        assertThat(PollingTable.rowFor(h(5)).interval).isEqualTo(h(1))
        assertThat(PollingTable.rowFor(h(4)).phase).isEqualTo(PollPhase.LIVE)
        assertThat(PollingTable.rowFor(m(5)).interval).isEqualTo(m(10))
    }

    @Test fun `never polled far out polls now via schedule data`() {
        val now = dep - Duration.ofDays(20)
        val d = decide(state(), now)
        assertThat(d.at).isEqualTo(now)
        assertThat(d.phase).isEqualTo(PollPhase.FAR)
        assertThat(d.mode).isEqualTo(PollMode.SCHEDULED)
        assertThat(d.data).isEqualTo(PollData.SCHEDULE)
        assertThat(d.includeInbound).isFalse()
    }

    @Test fun `far out polls weekly`() {
        val now = dep - Duration.ofDays(20)
        val d = decide(state(lastPolled = now), now)
        assertThat(d.at).isEqualTo(now + Duration.ofDays(7))
    }

    @Test fun `daily poll is pulled forward to the 7 day boundary`() {
        val last = dep - Duration.ofDays(7) - h(5)
        val d = decide(state(lastPolled = last), last)
        assertThat(d.at).isEqualTo(dep - Duration.ofDays(7))
        assertThat(d.phase).isEqualTo(PollPhase.WEEK)
    }

    @Test fun `week phase polls daily`() {
        val now = dep - Duration.ofDays(5)
        assertThat(decide(state(lastPolled = now), now).at).isEqualTo(now + h(24))
    }

    @Test fun `switches to live status data inside 48h`() {
        val now = dep - h(40)
        val d = decide(state(lastPolled = now), now)
        assertThat(d.at).isEqualTo(dep - h(24)) // daily interval, pulled forward to the hourly phase
        assertThat(d.data).isEqualTo(PollData.LIVE_STATUS)
        assertThat(d.includeInbound).isTrue() // that poll is 24 h out, where inbound tracking starts
    }

    @Test fun `day phase polls hourly with inbound`() {
        val now = dep - h(10)
        val d = decide(state(lastPolled = now), now)
        assertThat(d.at).isEqualTo(now + h(1))
        assertThat(d.phase).isEqualTo(PollPhase.DAY)
        assertThat(d.includeInbound).isTrue()
    }

    @Test fun `stops polling inbound once it landed`() {
        val now = dep - h(2)
        assertThat(decide(state(lastPolled = now, inboundLanded = true), now).includeInbound).isFalse()
    }

    @Test fun `hourly poll lands exactly on the live boundary and enters live mode`() {
        val last = dep - h(4) - m(20)
        val d = decide(state(lastPolled = last), last)
        assertThat(d.at).isEqualTo(dep - h(4))
        assertThat(d.mode).isEqualTo(PollMode.LIVE)
        assertThat(d.interval).isEqualTo(m(10))
    }

    @Test fun `live phase polls every 10 min`() {
        val now = dep - h(2)
        val d = decide(state(lastPolled = now), now)
        assertThat(d.mode).isEqualTo(PollMode.LIVE)
        assertThat(d.at).isEqualTo(now + m(10))
    }

    @Test fun `live continues past scheduled departure while not departed`() {
        val now = dep + m(20)
        val d = decide(state(lastPolled = now - m(10)), now)
        assertThat(d.mode).isEqualTo(PollMode.LIVE)
    }

    @Test fun `held at the gate past the grace period keeps polling every 15 min`() {
        val now = dep + m(40)
        val d = decide(state(lastPolled = now), now)
        assertThat(d.mode).isEqualTo(PollMode.LIVE)
        assertThat(d.at).isEqualTo(now + m(15))
        assertThat(d.interval).isEqualTo(m(15))
    }

    @Test fun `gives up waiting 3h after expected departure without actual departure`() {
        val now = dep + h(3) + m(1)
        val d = decide(state(lastPolled = now - m(15)), now)
        assertThat(d.mode).isEqualTo(PollMode.CATCH_UP)
        assertThat(d.at).isEqualTo(arr)
    }

    @Test fun `delayed flight extends the live window`() {
        val now = dep + m(45)
        val d = decide(state(lastPolled = now - m(10), expectedDep = dep + h(1)), now)
        assertThat(d.mode).isEqualTo(PollMode.LIVE)
    }

    @Test fun `delay pushes flight back into hourly phase`() {
        // 3h out on schedule but delayed 2h -> 5h out -> DAY.
        val now = dep - h(3)
        val d = decide(state(lastPolled = now, expectedDep = dep + h(2)), now)
        // Hourly cadence (not 10 min); the next poll is the start of the shifted live window.
        assertThat(d.at).isEqualTo(now + h(1))
        assertThat(d.at).isEqualTo(dep + h(2) - h(4))
        assertThat(d.mode).isEqualTo(PollMode.LIVE)
    }

    @Test fun `departed waits for catch-up at expected arrival`() {
        val now = dep + m(5)
        val d = decide(state(lastPolled = now, departed = true), now)
        assertThat(d.mode).isEqualTo(PollMode.CATCH_UP)
        assertThat(d.at).isEqualTo(arr)
    }

    @Test fun `after arrival time catch-up runs immediately`() {
        val now = arr + h(3)
        val d = decide(state(lastPolled = dep, departed = true), now)
        assertThat(d.mode).isEqualTo(PollMode.CATCH_UP)
        assertThat(d.at).isEqualTo(now)
    }

    @Test fun `catch-up that did not confirm landing retries every 15 min`() {
        val polled = arr + m(2)
        val d = decide(state(lastPolled = polled, departed = true), polled)
        assertThat(d.mode).isEqualTo(PollMode.CATCH_UP)
        assertThat(d.at).isEqualTo(polled + m(15))
    }

    @Test fun `after catch-up polls every 5 min for belt up to 30 min`() {
        val catchUp = arr + m(10)
        val d1 = decide(state(lastPolled = catchUp, departed = true, landed = true, catchUp = catchUp), catchUp)
        assertThat(d1.at).isEqualTo(catchUp + m(5))
        val d2 = decide(state(lastPolled = catchUp + m(25), departed = true, landed = true, catchUp = catchUp), catchUp + m(25))
        assertThat(d2.at).isEqualTo(catchUp + m(30))
        val d3 = decide(state(lastPolled = catchUp + m(30), departed = true, landed = true, catchUp = catchUp), catchUp + m(30))
        assertThat(d3).isEqualTo(PollDecision.DONE)
    }

    @Test fun `belt known after catch-up means done`() {
        val c = arr + m(10)
        assertThat(decide(state(lastPolled = c, landed = true, belt = true, catchUp = c), c)).isEqualTo(PollDecision.DONE)
    }

    @Test fun `cancelled is done`() {
        assertThat(decide(state(cancelled = true), dep - h(2))).isEqualTo(PollDecision.DONE)
    }

    @Test fun `conserve doubles intervals including live`() {
        val now = dep - h(10)
        assertThat(decide(state(lastPolled = now), now, CONSERVE).at).isEqualTo(now + h(2))
        val live = dep - h(2)
        val d = decide(state(lastPolled = live), live, CONSERVE)
        assertThat(d.interval).isEqualTo(m(20))
        assertThat(d.at).isEqualTo(live + m(20))
    }

    @Test fun `exhausted stops everything except one catch-up`() {
        val now = dep - h(2)
        val d = decide(state(lastPolled = now), now, EXHAUSTED)
        assertThat(d.mode).isEqualTo(PollMode.CATCH_UP)
        assertThat(d.at).isEqualTo(arr)
        val after = arr + m(5)
        assertThat(decide(state(lastPolled = now), after, EXHAUSTED).mode).isEqualTo(PollMode.CATCH_UP)
        val c = arr + m(10)
        assertThat(decide(state(lastPolled = c, landed = true, catchUp = c), c, EXHAUSTED)).isEqualTo(PollDecision.DONE)
    }

    @Test fun `overdue poll is scheduled now not in the past`() {
        val now = dep - h(10)
        val d = decide(state(lastPolled = now - h(5)), now)
        assertThat(d.at).isEqualTo(now)
    }

    @Test fun `manual entries skip schedule polling until live data horizon`() {
        val now = dep - Duration.ofDays(10)
        val d = decide(state(manual = true), now)
        assertThat(d.at).isEqualTo(dep - h(48))
        assertThat(d.data).isEqualTo(PollData.LIVE_STATUS)
    }

    @Test fun `app open polls only when stale`() {
        val now = dep - h(10)
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(lastPolled = now - m(4)), now, NORMAL)).isFalse()
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(lastPolled = now - m(6)), now, NORMAL)).isTrue()
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(lastPolled = now - m(6)), now, EXHAUSTED)).isFalse()
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(cancelled = true), now, NORMAL)).isFalse()
    }

    @Test fun `app open never refreshes flights still on schedule data`() {
        val now = dep - Duration.ofDays(10)
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(lastPolled = now - h(30)), now, NORMAL)).isFalse()
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(), now, NORMAL)).isFalse()
        val soon = dep - h(30)
        assertThat(PollingPlanner.shouldPollOnAppOpen(state(lastPolled = soon - h(2)), soon, NORMAL)).isTrue()
    }

    @Test fun `manual refresh is debounced`() {
        val now = dep - h(10)
        assertThat(PollingPlanner.shouldHonourManualRefresh(state(lastPolled = now - Duration.ofSeconds(30)), now, NORMAL)).isFalse()
        assertThat(PollingPlanner.shouldHonourManualRefresh(state(lastPolled = now - Duration.ofSeconds(61)), now, NORMAL)).isTrue()
    }

    @Test fun `full lifecycle simulation stays within expected call count`() {
        // Simulates every poll from 21 days out to belt known, counting calls.
        var now = dep - Duration.ofDays(21)
        var last: Instant? = null
        var calls = 0
        var inboundCalls = 0
        var catchUp: Instant? = null
        while (calls < 500) {
            val s = state(lastPolled = last, departed = now >= dep, landed = now >= arr, catchUp = catchUp)
            val d = decide(s, now)
            if (d.mode == PollMode.NONE) break
            now = d.at!!
            calls++
            if (d.includeInbound && now < dep - h(1)) inboundCalls++ // inbound lands ~1h before dep
            if (d.mode == PollMode.CATCH_UP) catchUp = now
            last = now
        }
        // 2 weekly + ~6 daily + 20 hourly + ~27 live + catch-up + 6 belt polls ≈ 60 (was ≈ 80)
        assertThat(calls).isIn(com.google.common.collect.Range.closed(55, 66))
        assertThat(inboundCalls).isIn(com.google.common.collect.Range.closed(30, 45))
    }
}
