package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.waypoint.core.database.user.entity.ApiCallLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ApiCallLogDao {
    @Insert suspend fun insert(log: ApiCallLogEntity)

    @Query("SELECT COALESCE(SUM(estimated_cost_usd), 0) FROM api_call_logs WHERE timestamp >= :sinceMillis")
    suspend fun costSince(sinceMillis: Long): Double

    @Query("SELECT COALESCE(SUM(estimated_cost_usd), 0) FROM api_call_logs WHERE timestamp >= :sinceMillis")
    fun observeCostSince(sinceMillis: Long): Flow<Double>

    @Query("SELECT COUNT(*) FROM api_call_logs WHERE timestamp >= :sinceMillis")
    fun observeCountSince(sinceMillis: Long): Flow<Int>

    @Query("SELECT * FROM api_call_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ApiCallLogEntity>>
}
