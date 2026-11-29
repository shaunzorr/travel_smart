package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.waypoint.core.database.user.entity.StayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StayDao {
    @Query("SELECT * FROM stays ORDER BY check_in ASC")
    fun observeAll(): Flow<List<StayEntity>>

    @Query("SELECT * FROM stays")
    suspend fun getAll(): List<StayEntity>

    /** Stays not yet checked out of by [date] (reminder planning). */
    @Query("SELECT * FROM stays WHERE check_out >= :date")
    suspend fun endingOnOrAfter(date: java.time.LocalDate): List<StayEntity>

    @Query("SELECT * FROM stays WHERE id = :id")
    suspend fun get(id: Long): StayEntity?

    @Insert suspend fun insert(stay: StayEntity): Long

    @Update suspend fun update(stay: StayEntity)

    @Query("DELETE FROM stays WHERE id = :id")
    suspend fun delete(id: Long)
}
