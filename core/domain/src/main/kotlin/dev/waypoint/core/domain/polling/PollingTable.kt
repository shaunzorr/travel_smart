package dev.waypoint.core.domain.polling

import java.time.Duration

/**
 * THE polling configuration. Every interval the app uses lives here.
 *
 * Rows are matched on time remaining until the expected departure. `startsAt` is the
 * time-to-departure at which the row begins (inclusive upper bound); rows are ordered
 * from furthest out to closest.
 */
object PollingTable {

    data class Row(val phase: PollPhase, val startsAt: Duration?, val interval: Duration)

    val rows: List<Row> = listOf(
        // Far-out checks use the schedules lookup, 4x the price of a live one, and schedules rarely
        // change: weekly beyond 7 days, daily inside it. (Daily/12-hourly cost ~$13 in 9 days.)
        Row(PollPhase.FAR, startsAt = null, interval = Duration.ofDays(7)),             // > 7 days out
        Row(PollPhase.WEEK, startsAt = Duration.ofDays(7), interval = Duration.ofHours(24)), // 7d → 24h
        Row(PollPhase.DAY, startsAt = Duration.ofHours(24), interval = Duration.ofMinutes(60)), // 24h → 4h
        Row(PollPhase.LIVE, startsAt = Duration.ofHours(4), interval = Duration.ofMinutes(10)), // 4h → departure
    )

    /** Normal 10-minute live polling continues this long past the expected departure. */
    val LIVE_GRACE_AFTER_DEPARTURE: Duration = Duration.ofMinutes(30)

    /**
     * If the provider still says "not departed" after the grace period, keep polling (slower) for
     * up to this long: airlines often don't update the estimate for a flight held at the gate,
     * and giving up early made the in-flight estimate start while the plane was still parked.
     */
    val MAX_GROUND_WAIT: Duration = Duration.ofHours(3)
    val GROUND_WAIT_INTERVAL: Duration = Duration.ofMinutes(15)

    /** Inbound aircraft is polled alongside the flight from this point. */
    val INBOUND_TRACKING_STARTS: Duration = Duration.ofHours(24)

    /** After the catch-up poll, keep checking for a baggage belt at this interval... */
    val BELT_POLL_INTERVAL: Duration = Duration.ofMinutes(5)

    /** ...for at most this long. */
    val BELT_POLL_WINDOW: Duration = Duration.ofMinutes(30)

    /** A catch-up poll that didn't confirm landing retries after this long... */
    val CATCH_UP_RETRY: Duration = Duration.ofMinutes(15)

    /** ...and gives up (treats the flight as caught up) this long after expected arrival. */
    val CATCH_UP_GIVE_UP: Duration = Duration.ofHours(6)

    /** Opening the app polls if the last poll is older than this. */
    val APP_OPEN_MIN_AGE: Duration = Duration.ofMinutes(5)

    /** Pull-to-refresh is ignored if a poll happened this recently (protects the budget from spam). */
    val MANUAL_REFRESH_MIN_AGE: Duration = Duration.ofSeconds(60)

    /**
     * AeroAPI's /flights/{ident} only covers ~2 days ahead. Beyond this, the schedule
     * endpoint is used instead (no gates/inbound that far out anyway).
     */
    val LIVE_DATA_HORIZON: Duration = Duration.ofHours(48)

    /** At ≥ 80 % of budget every interval is multiplied by this. */
    const val CONSERVE_MULTIPLIER: Long = 2

    /** Don't schedule polls closer together than this (guards against clock jitter loops). */
    val MIN_SPACING: Duration = Duration.ofMinutes(1)

    /** The narrowest row whose window contains [timeToDeparture]; FAR when beyond every window. */
    fun rowFor(timeToDeparture: Duration): Row =
        rows.filter { it.startsAt != null && timeToDeparture <= it.startsAt }
            .minByOrNull { it.startsAt!! }
            ?: rows.first { it.startsAt == null }

    /** Time-to-departure at which the row after [row] begins, or null for the last row. */
    fun nextRowStart(row: Row): Duration? = rows.getOrNull(rows.indexOf(row) + 1)?.startsAt
}

enum class PollPhase { FAR, WEEK, DAY, LIVE, AIRBORNE, POST_LANDING, DONE }
