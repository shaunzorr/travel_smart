package dev.waypoint.tracking

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.refresh.FlightRefresher
import dev.waypoint.core.data.refresh.RefreshRequest
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.UsageRepository
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.domain.polling.PollData
import dev.waypoint.core.domain.polling.PollDecision
import dev.waypoint.core.domain.polling.PollMode
import dev.waypoint.core.domain.polling.PollingPlanner
import dev.waypoint.core.domain.polling.TrackingState
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.domain.trips.Connections
import dev.waypoint.tracking.notify.EventNotifier
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** A flight together with what the planner wants done next. */
data class FlightPlan(
    val item: FlightWithBooking,
    val state: TrackingState,
    val decision: PollDecision,
    /** Settings → Notifications → Live departure countdown. */
    val liveCountdownOn: Boolean = true,
) {
    /** Polled by the foreground service (vs. WorkManager). */
    val wantsLiveService: Boolean
        get() = decision.mode == PollMode.LIVE && liveCountdownOn && item.booking?.notifications?.liveNotification != false
}

/**
 * Shared poll execution for the worker, the live service and foreground refreshes:
 * plan → refresh due flights → notify → mark notified.
 */
@Singleton
class PollCycle @Inject constructor(
    private val flights: FlightRepository,
    private val refresher: FlightRefresher,
    private val usage: UsageRepository,
    private val notifier: EventNotifier,
    private val settings: dev.waypoint.core.data.repository.SettingsRepository,
    private val clock: AppClock,
) {
    suspend fun budgetLevel(): BudgetLevel = usage.budgetStatus().level

    suspend fun plans(now: Instant = clock.now()): List<FlightPlan> {
        val level = budgetLevel()
        val live = settings.current().notifications.isOn(dev.waypoint.core.model.NotificationKind.LIVE_COUNTDOWN)
        return flights.trackable().mapNotNull { item ->
            val state = TrackingState.of(item.flight) ?: return@mapNotNull null
            FlightPlan(item, state, PollingPlanner.decide(state, now, level), live)
        }.filter { it.decision.mode != PollMode.NONE }
    }

    /** Polls every plan due by now (+[slack]) that [select] accepts. Returns the number polled. */
    suspend fun runDue(select: (FlightPlan) -> Boolean, slack: Duration = Duration.ofMinutes(2)): Int {
        val now = clock.now()
        var polled = 0
        for (plan in plans(now)) {
            val at = plan.decision.at ?: continue
            if (at.isAfter(now.plus(slack)) || !select(plan)) continue
            val r = poll(plan)
            polled++
            // Stop the whole cycle on errors that will hit every flight the same way.
            if (r is Outcome.Failure && r.error.isGlobal()) break
        }
        return polled
    }

    suspend fun poll(plan: FlightPlan): Outcome<Int> {
        val request = RefreshRequest(
            preferSchedule = plan.decision.data == PollData.SCHEDULE,
            includeInbound = plan.decision.includeInbound,
        )
        return when (val r = refresher.refresh(plan.item.flight.id, request)) {
            is Outcome.Failure -> r
            is Outcome.Success -> {
                checkConnections(before = plan.item.flight, after = r.value.flight)
                val shown = notifier.notify(r.value.flight, plan.item.booking, r.value.events)
                // Events the user opted out of are still "handled"; mark everything so nothing re-fires.
                flights.markNotified(r.value.events.map { it.id })
                Outcome.Success(shown.size)
            }
        }
    }

    /** Connection squeeze alerts: fire only when a poll pushes a connection across the threshold. */
    private suspend fun checkConnections(before: dev.waypoint.core.model.Flight, after: dev.waypoint.core.model.Flight) {
        val others = flights.trackable().map { it.flight }.filter { it.id != after.id }
        val old = Connections.forFlight(before.id, others + before).associateBy { it.inbound.id to it.outbound.id }
        for (c in Connections.forFlight(after.id, others + after)) {
            val prev = old[c.inbound.id to c.outbound.id]?.time
            if (Connections.becameTight(prev, c.time, Connections.DEFAULT_TIGHT)) notifier.notifyConnection(c)
        }
    }

    private fun AppError.isGlobal() =
        this == AppError.Offline || this == AppError.NoApiKey || this is AppError.Unauthorized || this is AppError.RateLimited
}
