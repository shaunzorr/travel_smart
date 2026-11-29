package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "flights",
    foreignKeys = [
        ForeignKey(entity = TripEntity::class, parentColumns = ["id"], childColumns = ["trip_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("trip_id"), Index("live_dep_scheduled"), Index("provider_flight_id")],
)
data class FlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "trip_id") val tripId: Long?,
    @ColumnInfo(name = "airline_iata") val airlineIata: String?,
    @ColumnInfo(name = "airline_icao") val airlineIcao: String?,
    /** Null for history entries recorded as just origin → destination + date. */
    @ColumnInfo(name = "flight_number") val flightNumber: String?,
    @ColumnInfo(name = "operating_ident") val operatingIdent: String?,
    /** Comma-separated designators, e.g. "AA7363,QR3412". */
    val codeshares: String,
    @ColumnInfo(name = "local_departure_date") val localDepartureDate: LocalDate,
    @Embedded(prefix = "origin_") val origin: AirportPointEmbedded,
    @Embedded(prefix = "dest_") val destination: AirportPointEmbedded,
    @Embedded(prefix = "live_") val live: LiveDataEmbedded,
    @ColumnInfo(name = "provider_id") val providerId: String?,
    @ColumnInfo(name = "provider_flight_id") val providerFlightId: String?,
    @ColumnInfo(name = "baseline_departure") val baselineDeparture: Instant?,
    @ColumnInfo(name = "baseline_arrival") val baselineArrival: Instant?,
    @ColumnInfo(name = "baseline_inbound_delay_min") val baselineInboundDelayMinutes: Long?,
    @ColumnInfo(name = "last_polled_at") val lastPolledAt: Instant?,
    @ColumnInfo(name = "catch_up_polled_at") val catchUpPolledAt: Instant?,
    @ColumnInfo(name = "is_manual_entry") val isManualEntry: Boolean,
    /** Past flight logged for stats: never polled. Added in v2. */
    @ColumnInfo(name = "is_historical", defaultValue = "0") val isHistorical: Boolean = false,
    /** v4: "I've taken off" tap (or GPS-detected takeoff) when provider data lags. */
    @ColumnInfo(name = "manual_takeoff_at") val manualTakeoffAt: java.time.Instant? = null,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)
