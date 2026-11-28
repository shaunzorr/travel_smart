package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Query
import dev.waypoint.core.database.user.entity.EventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM flight_events WHERE flight_id = :flightId ORDER BY occurred_at DESC, id DESC")
    fun observeForFlight(flightId: Long): Flow<List<EventEntity>>

    @Query("SELECT * FROM flight_events WHERE flight_id = :flightId ORDER BY occurred_at")
    suspend fun forFlight(flightId: Long): List<EventEntity>

    @androidx.room.Insert suspend fun insertAll(events: List<EventEntity>)

    @Query("SELECT * FROM flight_events WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<EventEntity>

    @Query("UPDATE flight_events SET notified = 1 WHERE id IN (:ids)")
    suspend fun markNotified(ids: List<Long>)
}
