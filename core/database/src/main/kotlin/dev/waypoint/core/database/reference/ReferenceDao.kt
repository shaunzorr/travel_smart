package dev.waypoint.core.database.reference

import androidx.room.Dao
import androidx.room.Query

@Dao
interface ReferenceDao {
    @Query("SELECT * FROM airports WHERE iata = :code OR icao = :code ORDER BY size DESC LIMIT 1")
    suspend fun airportByCode(code: String): AirportEntity?

    /** Code match first, then city/name prefix, ranked by airport size. */
    @Query(
        """SELECT * FROM airports
           WHERE iata = :q OR icao = :q OR city LIKE :q || '%' OR name LIKE '%' || :q || '%'
           ORDER BY (iata = :q) DESC, (icao = :q) DESC, size DESC, name
           LIMIT :limit""",
    )
    suspend fun searchAirports(q: String, limit: Int): List<AirportEntity>

    /** Candidates in a lat/lon box (callers pick the true nearest by great-circle distance). */
    @Query("SELECT * FROM airports WHERE latitude BETWEEN :minLat AND :maxLat AND longitude BETWEEN :minLon AND :maxLon AND size >= :minSize")
    suspend fun airportsIn(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double, minSize: Int): List<AirportEntity>

    /** Major airports (size 3) in a box: city names for map labels. */
    @Query("SELECT * FROM airports WHERE size = 3 AND latitude BETWEEN :minLat AND :maxLat AND longitude BETWEEN :minLon AND :maxLon")
    suspend fun majorAirportsIn(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): List<AirportEntity>

    @Query("SELECT * FROM aircraft_types WHERE icao_code = :code")
    suspend fun aircraftType(code: String): AircraftTypeEntity?

    @Query("SELECT * FROM airlines WHERE iata = :code OR icao = :code LIMIT 1")
    suspend fun airline(code: String): AirlineEntity?

    @Query("SELECT COUNT(*) FROM airports")
    suspend fun airportCount(): Int
}
