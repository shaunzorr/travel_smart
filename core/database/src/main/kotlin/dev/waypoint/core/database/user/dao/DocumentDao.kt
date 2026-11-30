package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.waypoint.core.database.user.entity.DocumentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY created_at DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents")
    suspend fun getAll(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: Long): DocumentEntity?

    /** Every file name still referenced (the store deletes the rest). */
    @Query("SELECT file_name FROM documents WHERE file_name IS NOT NULL")
    suspend fun fileNames(): List<String>

    @Insert suspend fun insert(doc: DocumentEntity): Long

    @Update suspend fun update(doc: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: Long)
}
