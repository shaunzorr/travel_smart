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

    @Insert suspend fun insert(trip: TripEntity): Long

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun delete(id: Long)
}
