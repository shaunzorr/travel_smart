package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.database.user.entity.FlightEntity
import dev.waypoint.core.database.user.entity.SnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FlightDao {
    @Query("SELECT * FROM flights ORDER BY live_dep_scheduled ASC")
    fun observeAll(): Flow<List<FlightEntity>>

    @Query("SELECT * FROM flights WHERE id = :id")
    fun observe(id: Long): Flow<FlightEntity?>

    @Query("SELECT * FROM flights WHERE id = :id")
    suspend fun get(id: Long): FlightEntity?

    @Query("SELECT * FROM flights")
    suspend fun getAll(): List<FlightEntity>

    /** Flights that may still need polling: not cancelled and not fully caught up after landing. */
    @Query(
        """SELECT * FROM flights
           WHERE live_status != 'CANCELLED'
             AND is_historical = 0
             AND flight_number IS NOT NULL
             AND NOT (catch_up_polled_at IS NOT NULL AND (live_baggage_belt IS NOT NULL OR catch_up_polled_at < :beltWindowCutoff))
           ORDER BY live_dep_scheduled ASC""",
    )
    suspend fun getTrackable(beltWindowCutoff: Long): List<FlightEntity>

    @Insert suspend fun insert(flight: FlightEntity): Long

    @Update suspend fun update(flight: FlightEntity)

    @Query("DELETE FROM flights WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE flights SET manual_takeoff_at = :at WHERE id = :id")
    suspend fun setManualTakeoff(id: Long, at: Long?)

    @Query("UPDATE flights SET trip_id = :tripId WHERE id = :id")
    suspend fun setTrip(id: Long, tripId: Long?)

    @Query("UPDATE flights SET trip_id = NULL WHERE trip_id = :tripId")
    suspend fun clearTrip(tripId: Long)

    @Query("UPDATE flights SET last_polled_at = :at WHERE id = :id")
    suspend fun markPolled(id: Long, at: Long)

    @Insert suspend fun insertSnapshot(snapshot: SnapshotEntity): Long

    @Insert suspend fun insertEvents(events: List<EventEntity>): List<Long>

    @Query("SELECT * FROM flight_snapshots WHERE flight_id = :flightId ORDER BY polled_at DESC, id DESC LIMIT 1")
    suspend fun latestSnapshot(flightId: Long): SnapshotEntity?

    /** Persists one poll atomically: new current state, its snapshot, and derived events. */
    @Transaction
    suspend fun recordPoll(flight: FlightEntity, snapshot: SnapshotEntity, events: List<EventEntity>): List<Long> {
        update(flight)
        insertSnapshot(snapshot)
        return if (events.isEmpty()) emptyList() else insertEvents(events)
    }
}
