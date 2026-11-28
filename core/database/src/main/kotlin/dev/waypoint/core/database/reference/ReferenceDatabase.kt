package dev.waypoint.core.database.reference

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Read-only reference data shipped as `assets/reference.db`. Kept separate from the user's
 * database so updating airports is "ship a new asset, bump [VERSION]" — destructive
 * re-copy is safe here because nothing in it belongs to the user.
 */
@Database(entities = [AirportEntity::class, AircraftTypeEntity::class], version = ReferenceDatabase.VERSION, exportSchema = true)
abstract class ReferenceDatabase : RoomDatabase() {
    abstract fun referenceDao(): ReferenceDao

    companion object {
        const val VERSION = 1
        const val NAME = "reference.db"
        const val ASSET = "reference.db"
    }
}
