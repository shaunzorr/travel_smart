package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.waypoint.core.database.user.entity.TripEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY id DESC")
    fun observeAll(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips")
    suspend fun getAll(): List<TripEntity>

    @Insert suspend fun insert(trip: TripEntity): Long

    @Query("UPDATE trips SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    /** Deletes [id] if it no longer has flights or stays (its last flight was removed or moved). */
    @Query(
        "DELETE FROM trips WHERE id = :id AND id NOT IN (SELECT trip_id FROM flights WHERE trip_id IS NOT NULL) " +
            "AND id NOT IN (SELECT trip_id FROM stays) AND id NOT IN (SELECT trip_id FROM plans) " +
            "AND id NOT IN (SELECT trip_id FROM documents WHERE trip_id IS NOT NULL) AND id NOT IN (SELECT trip_id FROM checklist_items)",
    )
    suspend fun deleteIfEmpty(id: Long)

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun delete(id: Long)
}
