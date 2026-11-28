package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.waypoint.core.database.user.entity.ProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Upsert suspend fun upsert(profile: ProfileEntity)
}
