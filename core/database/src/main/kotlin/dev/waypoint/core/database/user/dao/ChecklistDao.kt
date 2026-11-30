package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.waypoint.core.database.user.entity.ChecklistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChecklistDao {
    @Query("SELECT * FROM checklist_items ORDER BY position ASC, id ASC")
    fun observeAll(): Flow<List<ChecklistEntity>>

    @Query("SELECT * FROM checklist_items")
    suspend fun getAll(): List<ChecklistEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM checklist_items WHERE trip_id = :tripId")
    suspend fun maxPosition(tripId: Long): Int

    @Insert suspend fun insertAll(items: List<ChecklistEntity>)

    @Query("UPDATE checklist_items SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("UPDATE checklist_items SET text = :text WHERE id = :id")
    suspend fun rename(id: Long, text: String)

    @Query("DELETE FROM checklist_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM checklist_items WHERE trip_id = :tripId AND done = 1")
    suspend fun clearDone(tripId: Long)

    @Query("UPDATE checklist_items SET done = 0 WHERE trip_id = :tripId")
    suspend fun uncheckAll(tripId: Long)
}
