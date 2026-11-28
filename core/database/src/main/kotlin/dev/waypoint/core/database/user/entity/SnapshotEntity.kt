package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.ZoneId

@Entity(
    tableName = "flight_snapshots",
    foreignKeys = [
        ForeignKey(entity = FlightEntity::class, parentColumns = ["id"], childColumns = ["flight_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["flight_id", "polled_at"])],
)
data class SnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "flight_id") val flightId: Long,
    @ColumnInfo(name = "polled_at") val polledAt: Instant,
    @ColumnInfo(name = "provider_id") val providerId: String,
    @Embedded(prefix = "live_") val live: LiveDataEmbedded,
    @ColumnInfo(name = "flight_label") val flightLabel: String,
    @ColumnInfo(name = "origin_zone") val originZone: ZoneId,
    @ColumnInfo(name = "destination_zone") val destinationZone: ZoneId,
)
