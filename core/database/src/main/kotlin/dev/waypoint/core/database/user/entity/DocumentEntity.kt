package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.waypoint.core.model.DocumentKind
import java.time.Instant
import java.time.LocalDate

/**
 * Document metadata. The file itself lives in the app's private documents folder ([fileName]).
 * Deleting the trip, flight, stay or plan it belongs to deletes this row; orphaned files are
 * swept by the document store.
 */
@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["trip_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = FlightEntity::class, parentColumns = ["id"], childColumns = ["flight_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = StayEntity::class, parentColumns = ["id"], childColumns = ["stay_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PlanEntity::class, parentColumns = ["id"], childColumns = ["plan_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("trip_id"), Index("flight_id"), Index("stay_id"), Index("plan_id")],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "trip_id") val tripId: Long?,
    @ColumnInfo(name = "flight_id") val flightId: Long?,
    @ColumnInfo(name = "stay_id") val stayId: Long?,
    @ColumnInfo(name = "plan_id") val planId: Long?,
    val kind: DocumentKind,
    val title: String,
    val reference: String?,
    val phone: String?,
    @ColumnInfo(name = "expires_on") val expiresOn: LocalDate?,
    val notes: String?,
    @ColumnInfo(name = "file_name") val fileName: String?,
    @ColumnInfo(name = "file_display_name") val fileDisplayName: String?,
    @ColumnInfo(name = "file_mime") val fileMime: String?,
    @ColumnInfo(name = "file_size") val fileSize: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)
