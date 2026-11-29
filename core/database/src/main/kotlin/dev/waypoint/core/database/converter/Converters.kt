package dev.waypoint.core.database.converter

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import dev.waypoint.core.common.time.ZoneResolver

/** Instants as epoch millis, dates as ISO strings (sortable, human readable in a DB browser). */
internal class Converters {
    @TypeConverter fun instantToLong(i: Instant?): Long? = i?.toEpochMilli()
    @TypeConverter fun longToInstant(l: Long?): Instant? = l?.let(Instant::ofEpochMilli)

    @TypeConverter fun dateToString(d: LocalDate?): String? = d?.toString()
    @TypeConverter fun stringToDate(s: String?): LocalDate? = s?.let(LocalDate::parse)

    @TypeConverter fun timeToString(t: java.time.LocalTime?): String? = t?.toString()
    @TypeConverter fun stringToTime(s: String?): java.time.LocalTime? = s?.let(java.time.LocalTime::parse)

    @TypeConverter fun zoneToString(z: ZoneId?): String? = z?.id
    @TypeConverter fun stringToZone(s: String?): ZoneId? = s?.let(ZoneResolver::resolveOrUtc)
}
