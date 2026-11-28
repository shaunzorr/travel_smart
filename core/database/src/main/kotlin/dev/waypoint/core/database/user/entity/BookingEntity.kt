package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.model.SeatTypeSource
import java.time.Instant

@Entity(
    tableName = "bookings",
    foreignKeys = [
        ForeignKey(entity = FlightEntity::class, parentColumns = ["id"], childColumns = ["flight_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class BookingEntity(
    @PrimaryKey @ColumnInfo(name = "flight_id") val flightId: Long,
    @ColumnInfo(name = "booking_reference") val bookingReference: String?,
    val seat: String?,
    @ColumnInfo(name = "cabin_class") val cabinClass: CabinClass,
    @ColumnInfo(name = "seat_type") val seatType: SeatType,
    @ColumnInfo(name = "seat_type_source") val seatTypeSource: SeatTypeSource,
    @ColumnInfo(name = "check_in_opens_at") val checkInOpensAt: Instant?,
    val notes: String?,
    @ColumnInfo(name = "notify_changes") val notifyChanges: Boolean,
    @ColumnInfo(name = "notify_inbound") val notifyInbound: Boolean,
    @ColumnInfo(name = "notify_live") val notifyLive: Boolean,
)
