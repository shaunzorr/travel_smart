package dev.waypoint.core.data.repository

import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.dao.FlightDao
import dev.waypoint.core.database.user.dao.TripDao
import dev.waypoint.core.database.user.entity.TripEntity
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.Trip
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A trip with its legs; dates derive from the legs (and, later, hotels). */
data class TripWithFlights(val trip: Trip, val flights: List<FlightWithBooking>) {
    val legs get() = flights.sortedBy { it.flight.live.departure.best }
    val startDate get() = legs.firstOrNull()?.flight?.localDepartureDate
    val endDate get() = legs.lastOrNull()?.flight?.let { f ->
        f.live.arrival.best?.atZone(f.destination.timeZone)?.toLocalDate() ?: f.localDepartureDate
    }
}

@Singleton
class TripRepository @Inject constructor(
    private val trips: TripDao,
    private val flightDao: FlightDao,
    private val flights: FlightRepository,
) {
    fun observeTrips(): Flow<List<TripWithFlights>> = combine(trips.observeAll(), flights.observeFlights()) { ts, fs ->
        val byTrip = fs.groupBy { it.flight.tripId }
        ts.map { t -> TripWithFlights(t.toModel(), byTrip[t.id].orEmpty()) }
            .sortedByDescending { it.startDate }
    }

    suspend fun createAndAssign(name: String, flightId: Long): Long {
        val id = trips.insert(TripEntity(name = name.trim().ifEmpty { "Trip" }))
        assign(flightId, id)
        return id
    }

    suspend fun assign(flightId: Long, tripId: Long?) {
        flightDao.setTrip(flightId, tripId)
        trips.deleteEmpty()
    }

    suspend fun rename(tripId: Long, name: String) = trips.rename(tripId, name.trim())
}
