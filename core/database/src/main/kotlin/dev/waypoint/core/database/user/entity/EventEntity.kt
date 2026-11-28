package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.waypoint.core.model.FlightEventType
import java.time.Instant

@Entity(
    tableName = "flight_events",
    foreignKeys = [
        ForeignKey(entity = FlightEntity::class, parentColumns = ["id"], childColumns = ["flight_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["flight_id", "occurred_at"]), Index("notified")],
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "flight_id") val flightId: Long,
    val type: FlightEventType,
    @ColumnInfo(name = "occurred_at") val occurredAt: Instant,
    @ColumnInfo(name = "old_value") val oldValue: String?,
    @ColumnInfo(name = "new_value") val newValue: String?,
    val message: String,
    val notified: Boolean,
)
