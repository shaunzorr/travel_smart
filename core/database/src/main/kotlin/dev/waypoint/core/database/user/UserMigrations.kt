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

    /** v6 → v7: the documents, plans and packing-list features were removed. */
    @androidx.room.DeleteTable.Entries(
        androidx.room.DeleteTable(tableName = "documents"),
        androidx.room.DeleteTable(tableName = "plans"),
        androidx.room.DeleteTable(tableName = "checklist_items"),
    )
    class DropTripContent : androidx.room.migration.AutoMigrationSpec
}
