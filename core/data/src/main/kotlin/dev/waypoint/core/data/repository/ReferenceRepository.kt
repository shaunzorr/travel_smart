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

    /** Nearest medium/large airport within ~[radiusDeg]°, for "near Darwin" style position text. */
    suspend fun nearestAirport(lat: Double, lon: Double, radiusDeg: Double = 8.0): Pair<Airport, Double>? {
        val candidates = dao.airportsIn(lat - radiusDeg, lat + radiusDeg, lon - radiusDeg, lon + radiusDeg, minSize = 2).map { it.toModel() }
        return candidates.map { it to dev.waypoint.core.common.geo.GeoMath.greatCircleKm(lat, lon, it.latitude, it.longitude) }.minByOrNull { it.second }
    }

    suspend fun aircraftType(icao: String?): AircraftType? = icao?.let { dao.aircraftType(it.uppercase())?.toModel() }

    suspend fun point(code: String): AirportPoint? = airport(code)?.toPoint()
}
