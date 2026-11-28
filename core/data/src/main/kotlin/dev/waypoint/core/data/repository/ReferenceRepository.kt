package dev.waypoint.core.data.repository

import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.reference.ReferenceDao
import dev.waypoint.core.model.AircraftType
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.AirportPoint
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReferenceRepository @Inject constructor(private val dao: ReferenceDao) {
    suspend fun airport(code: String): Airport? = dao.airportByCode(code.trim().uppercase())?.toModel()

    suspend fun searchAirports(query: String, limit: Int = 20): List<Airport> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return dao.searchAirports(q.uppercase().takeIf { it.length <= 4 && it.all(Char::isLetterOrDigit) } ?: q, limit)
            .map { it.toModel() }
    }

    suspend fun aircraftType(icao: String?): AircraftType? = icao?.let { dao.aircraftType(it.uppercase())?.toModel() }

    suspend fun point(code: String): AirportPoint? = airport(code)?.toPoint()
}
