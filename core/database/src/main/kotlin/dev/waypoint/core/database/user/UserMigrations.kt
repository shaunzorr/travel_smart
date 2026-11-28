package dev.waypoint.core.database.user

import androidx.room.migration.Migration

/**
 * Hand-written migrations for [WaypointDatabase]. Schemas for every version are exported to
 * `core/database/schemas/` and committed; diff the JSON to write each migration.
 *
 * v1 → v2 is a Room AutoMigration (see WaypointDatabase); add hand-written ones here only when
 * Room can't infer the change (renames, data transforms).
 */
object UserMigrations {
    val ALL: Array<Migration> = arrayOf()
}
