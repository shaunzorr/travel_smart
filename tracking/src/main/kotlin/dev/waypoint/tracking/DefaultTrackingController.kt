package dev.waypoint.tracking

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.coroutines.ApplicationScope
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.tracking.RefreshOutcome
import dev.waypoint.core.data.tracking.SkipReason
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.domain.polling.PollingPlanner
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Singleton
internal class DefaultTrackingController @Inject constructor(
    private val cycle: PollCycle,
    private val scheduler: TrackingScheduler,
    private val settings: SettingsRepository,
    private val clock: AppClock,
    @ApplicationScope private val scope: CoroutineScope,
) : TrackingController {

    override fun reschedule() {
        scope.launch { runCatching { scheduler.apply() } }
    }

    override suspend fun refresh(flightId: Long): RefreshOutcome {
        if (!settings.current().hasApiKey) return RefreshOutcome.Skipped(SkipReason.NO_API_KEY)
        val now = clock.now()
        val plan = cycle.plans(now).firstOrNull { it.item.flight.id == flightId }
            ?: return RefreshOutcome.Skipped(SkipReason.NOT_TRACKABLE)
        val level = cycle.budgetLevel()
        if (level == BudgetLevel.EXHAUSTED) return RefreshOutcome.Skipped(SkipReason.BUDGET_EXHAUSTED)
        if (!PollingPlanner.shouldHonourManualRefresh(plan.state, now, level)) return RefreshOutcome.Skipped(SkipReason.TOO_SOON)
        val result = cycle.poll(plan)
        reschedule()
        return when (result) {
            is Outcome.Success -> RefreshOutcome.Updated(result.value)
            is Outcome.Failure -> RefreshOutcome.Failed(result.error)
        }
    }

    override fun onAppForeground() {
        scope.launch {
            runCatching {
                if (settings.current().hasApiKey) {
                    val now = clock.now()
                    val level = cycle.budgetLevel()
                    for (plan in cycle.plans(now)) {
                        if (!PollingPlanner.shouldPollOnAppOpen(plan.state, now, level)) continue
                        val r = cycle.poll(plan)
                        if (r is Outcome.Failure && (r.error == AppError.Offline || r.error is AppError.RateLimited)) break
                    }
                }
                scheduler.apply()
            }
        }
    }
}
