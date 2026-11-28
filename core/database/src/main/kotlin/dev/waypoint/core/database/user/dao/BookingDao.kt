package dev.waypoint.core.database.user.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.waypoint.core.database.user.entity.BookingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookingDao {
    @Query("SELECT * FROM bookings WHERE flight_id = :flightId")
    fun observe(flightId: Long): Flow<BookingEntity?>

    @Query("SELECT * FROM bookings")
    fun observeAll(): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings WHERE flight_id = :flightId")
    suspend fun get(flightId: Long): BookingEntity?

    @Upsert suspend fun upsert(booking: BookingEntity)
}
