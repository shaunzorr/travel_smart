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

    /** Trips nobody references any more (last flight removed or reassigned). */
    @Query("DELETE FROM trips WHERE id NOT IN (SELECT DISTINCT trip_id FROM flights WHERE trip_id IS NOT NULL)")
    suspend fun deleteEmpty()

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun delete(id: Long)
}
