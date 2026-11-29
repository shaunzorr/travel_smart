package dev.waypoint.core.database.user

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import dev.waypoint.core.database.converter.Converters
import dev.waypoint.core.database.user.dao.ApiCallLogDao
import dev.waypoint.core.database.user.dao.BookingDao
import dev.waypoint.core.database.user.dao.EventDao
import dev.waypoint.core.database.user.dao.FlightDao
import dev.waypoint.core.database.user.dao.ProfileDao
import dev.waypoint.core.database.user.dao.TripDao
import dev.waypoint.core.database.user.entity.ApiCallLogEntity
import dev.waypoint.core.database.user.entity.BookingEntity
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.database.user.entity.FlightEntity
import dev.waypoint.core.database.user.entity.ProfileEntity
import dev.waypoint.core.database.user.entity.SnapshotEntity
import dev.waypoint.core.database.user.entity.TripEntity

/**
 * The user's own data. Every schema change needs a migration in [UserMigrations] — this
 * database must never be destructively migrated.
 */
@Database(
    entities = [
        TripEntity::class,
        FlightEntity::class,
        BookingEntity::class,
        SnapshotEntity::class,
        EventEntity::class,
        ApiCallLogEntity::class,
        ProfileEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        // v2: flights.flight_number nullable + flights.is_historical (Room rebuilds the table, data kept).
        AutoMigration(from = 1, to = 2),
        // v3: bookings.leave_buffer_min + bookings.drive_min (nullable, additive).
        AutoMigration(from = 2, to = 3),
        // v4: flights.manual_takeoff_at (nullable, additive).
        AutoMigration(from = 3, to = 4),
    ],
)
@TypeConverters(Converters::class)
abstract class WaypointDatabase : RoomDatabase() {
    abstract fun flightDao(): FlightDao
    abstract fun eventDao(): EventDao
    abstract fun bookingDao(): BookingDao
    abstract fun tripDao(): TripDao
    abstract fun apiCallLogDao(): ApiCallLogDao
    abstract fun profileDao(): ProfileDao

    companion object { const val NAME = "waypoint.db" }
}
