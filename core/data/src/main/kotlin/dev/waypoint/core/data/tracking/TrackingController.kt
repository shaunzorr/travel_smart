package dev.waypoint.core.data.tracking

import dev.waypoint.core.common.AppError

/**
 * What the UI needs from background tracking, without depending on WorkManager or services.
 * Implemented in :tracking.
 */
interface TrackingController {
    /** Recompute schedules after flights or settings change. Cheap and idempotent. */
    fun reschedule()

    /** Pull-to-refresh / detail refresh. Debounced and budget-checked. */
    suspend fun refresh(flightId: Long): RefreshOutcome

    /** App came to foreground: poll stale active flights. */
    fun onAppForeground()
}

sealed interface RefreshOutcome {
    data class Updated(val newEvents: Int) : RefreshOutcome
    data class Skipped(val reason: SkipReason) : RefreshOutcome
    data class Failed(val error: AppError) : RefreshOutcome
}

enum class SkipReason { TOO_SOON, BUDGET_EXHAUSTED, NOT_TRACKABLE, NO_API_KEY }
