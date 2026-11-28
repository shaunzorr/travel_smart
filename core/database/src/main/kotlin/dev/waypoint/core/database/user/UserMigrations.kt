package dev.waypoint.core.database.user

import androidx.room.migration.Migration

/**
 * Hand-written migrations for [WaypointDatabase]. Schemas for every version are exported to
 * `core/database/schemas/` and committed; diff the JSON to write each migration.
 *
 * Planned: v2 adds `hotels` (trip_id FK) and leave-for-airport overrides on bookings (Phase 2).
 */
object UserMigrations {
    val ALL: Array<Migration> = arrayOf()
}
