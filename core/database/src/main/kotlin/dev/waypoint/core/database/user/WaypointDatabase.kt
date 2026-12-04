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
import dev.waypoint.core.database.user.dao.StayDao
import dev.waypoint.core.database.user.dao.TripDao
import dev.waypoint.core.database.user.entity.ApiCallLogEntity
import dev.waypoint.core.database.user.entity.BookingEntity
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.database.user.entity.FlightEntity
import dev.waypoint.core.database.user.entity.ProfileEntity
import dev.waypoint.core.database.user.entity.SnapshotEntity
import dev.waypoint.core.database.user.entity.StayEntity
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
        StayEntity::class,
    ],
    version = 7,
    exportSchema = true,
    autoMigrations = [
        // v2: flights.flight_number nullable + flights.is_historical (Room rebuilds the table, data kept).
        AutoMigration(from = 1, to = 2),
        // v3: bookings.leave_buffer_min + bookings.drive_min (nullable, additive).
        AutoMigration(from = 2, to = 3),
        // v4: flights.manual_takeoff_at (nullable, additive).
        AutoMigration(from = 3, to = 4),
        // v5: new stays table (hotels, rentals), FK to trips with cascade delete.
        AutoMigration(from = 4, to = 5),
        // v6: plans, documents (file metadata), checklist_items; all FK-cascade from their owner.
        AutoMigration(from = 5, to = 6),
        // v7: documents, plans and packing lists removed from the app; their tables are dropped.
        AutoMigration(from = 6, to = 7, spec = UserMigrations.DropTripContent::class),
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
    abstract fun stayDao(): StayDao

    companion object { const val NAME = "waypoint.db" }
}
