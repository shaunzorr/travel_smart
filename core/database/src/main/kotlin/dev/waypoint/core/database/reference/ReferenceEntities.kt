package dev.waypoint.core.database.reference

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Bundled OurAirports data with IANA zones resolved at build time (tools/reference/).
 * Keyed by ICAO-ish ident because some IATA codes are missing; IATA is indexed separately.
 */
@Entity(tableName = "airports", indices = [Index("iata"), Index("icao")])
data class AirportEntity(
    @PrimaryKey val ident: String,
    val iata: String?,
    val icao: String?,
    val name: String,
    val city: String?,
    @ColumnInfo(name = "country_code") val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "time_zone") val timeZone: String,
    /** large=3, medium=2, small=1. Ranks search results. */
    val size: Int,
)

@Entity(tableName = "aircraft_types")
data class AircraftTypeEntity(
    @PrimaryKey @ColumnInfo(name = "icao_code") val icaoCode: String,
    val name: String,
    val manufacturer: String,
    val layout: String,
    @ColumnInfo(name = "is_widebody") val isWidebody: Boolean,
)

/** Active airlines from OpenFlights (ODbL — attributed in Settings → About data). One row per IATA code. */
@Entity(tableName = "airlines", indices = [Index("icao")])
data class AirlineEntity(
    @PrimaryKey val iata: String,
    val icao: String?,
    val name: String,
    val country: String?,
)
