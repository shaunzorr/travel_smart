package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.waypoint.core.model.PlanKind
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Entity(
    tableName = "plans",
    foreignKeys = [ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["trip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("trip_id")],
)
data class PlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "trip_id") val tripId: Long,
    val kind: PlanKind,
    val title: String,
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    @ColumnInfo(name = "start_time") val startTime: LocalTime?,
    @ColumnInfo(name = "end_date") val endDate: LocalDate?,
    @ColumnInfo(name = "end_time") val endTime: LocalTime?,
    @ColumnInfo(name = "time_zone") val timeZone: ZoneId,
    val location: String?,
    @ColumnInfo(name = "end_location") val endLocation: String?,
    val confirmation: String?,
    val phone: String?,
    val link: String?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)
