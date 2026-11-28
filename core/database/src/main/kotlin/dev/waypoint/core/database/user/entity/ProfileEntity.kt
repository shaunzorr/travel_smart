package dev.waypoint.core.database.user.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.ZoneId

/** Single-row table (id is always [SINGLETON_ID]). */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "home_airport_code") val homeAirportCode: String?,
    @ColumnInfo(name = "home_time_zone") val homeTimeZone: ZoneId?,
    @ColumnInfo(name = "passport_expiry") val passportExpiry: LocalDate?,
) {
    companion object { const val SINGLETON_ID = 1 }
}
