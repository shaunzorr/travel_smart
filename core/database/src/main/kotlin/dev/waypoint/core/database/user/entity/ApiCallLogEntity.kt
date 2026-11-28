package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(tableName = "api_call_logs", indices = [Index("timestamp")])
data class ApiCallLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Instant,
    val provider: String,
    val endpoint: String,
    @ColumnInfo(name = "result_sets") val resultSets: Int,
    @ColumnInfo(name = "estimated_cost_usd") val estimatedCostUsd: Double,
    @ColumnInfo(name = "http_status") val httpStatus: Int?,
    val success: Boolean,
)
