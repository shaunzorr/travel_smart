package dev.waypoint.core.common.time

import java.time.Instant
import java.time.ZoneId

/** Injected everywhere time matters so scheduling logic is testable. */
interface AppClock {
    fun now(): Instant
    fun zone(): ZoneId
}

object SystemAppClock : AppClock {
    override fun now(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

class FixedAppClock(var instant: Instant, private val zoneId: ZoneId = ZoneId.of("UTC")) : AppClock {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zoneId
}
