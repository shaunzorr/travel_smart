package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.waypoint.core.model.StayKind
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** A hotel, rental or other stay. Deleting its trip deletes it (a stay has no meaning alone). */
@Entity(
    tableName = "stays",
    foreignKeys = [ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["trip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("trip_id")],
)
data class StayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "trip_id") val tripId: Long,
    val kind: StayKind,
    val name: String,
    val address: String?,
    @ColumnInfo(name = "check_in") val checkIn: LocalDate,
    @ColumnInfo(name = "check_out") val checkOut: LocalDate,
    @ColumnInfo(name = "check_in_time") val checkInTime: LocalTime?,
    @ColumnInfo(name = "check_out_time") val checkOutTime: LocalTime?,
    @ColumnInfo(name = "time_zone") val timeZone: ZoneId,
    val confirmation: String?,
    val phone: String?,
    val link: String?,
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)
