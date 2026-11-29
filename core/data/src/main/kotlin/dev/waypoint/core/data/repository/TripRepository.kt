package dev.waypoint.core.data.repository

import androidx.room.withTransaction
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.WaypointDatabase
import dev.waypoint.core.database.user.dao.FlightDao
import dev.waypoint.core.database.user.dao.TripDao
import dev.waypoint.core.database.user.entity.TripEntity
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.core.domain.trips.TripSummaries
import dev.waypoint.core.domain.trips.TripSummary
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.Trip
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** A trip with its legs; dates derive from the legs (and, later, hotels). */
data class TripWithFlights(val trip: Trip, val flights: List<FlightWithBooking>) {
    val legs get() = flights.sortedBy { it.flight.live.departure.best }
    val startDate get() = legs.firstOrNull()?.flight?.localDepartureDate
    val endDate get() = legs.lastOrNull()?.flight?.let { f ->
        f.live.arrival.best?.atZone(f.destination.timeZone)?.toLocalDate() ?: f.localDepartureDate
    }
}

/** A trip plus its offline roll-up (distance, time, gaps, phase) and the airports it touches. */
data class TripOverview(val trip: TripWithFlights, val summary: TripSummary, val airports: Map<String, Airport>) {
    val id: Long get() = trip.trip.id
    val name: String get() = trip.trip.name
}

@Singleton
class TripRepository @Inject constructor(
    private val db: WaypointDatabase,
    private val trips: TripDao,
    private val flightDao: FlightDao,
    private val flights: FlightRepository,
    private val reference: ReferenceRepository,
    private val clock: AppClock,
) {
    private val airportCache = ConcurrentHashMap<String, Airport>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    fun observeTrips(): Flow<List<TripWithFlights>> = combine(trips.observeAll(), flights.observeFlights()) { ts, fs ->
        val byTrip = fs.groupBy { it.flight.tripId }
        ts.map { t -> TripWithFlights(t.toModel(), byTrip[t.id].orEmpty()) }
            .sortedByDescending { it.startDate }
    }

    /** Every trip with its summary: upcoming and in-progress first (soonest first), then past (latest first). */
    fun observeOverviews(): Flow<List<TripOverview>> = observeTrips().map { list ->
        val now = clock.now()
        val all = list.map { overview(it, now) }
        val (past, current) = all.partition { it.summary.phase == TripPhase.COMPLETED || it.summary.phase == TripPhase.EMPTY }
        current.sortedWith(compareBy({ it.summary.phase != TripPhase.IN_PROGRESS }, { it.summary.start })) +
            past.sortedByDescending { it.summary.start }
    }

    fun observeOverview(tripId: Long): Flow<TripOverview?> = observeTrips().map { list ->
        list.firstOrNull { it.trip.id == tripId }?.let { overview(it, clock.now()) }
    }

    private suspend fun overview(t: TripWithFlights, now: java.time.Instant): TripOverview {
        val codes = t.flights.flatMap { listOf(it.flight.origin.code, it.flight.destination.code) }.toSet()
        val airports = codes.mapNotNull { airport(it)?.let { a -> it to a } }.toMap()
        return TripOverview(t, TripSummaries.of(t.flights.map { it.flight }, airports::get, now), airports)
    }

    private suspend fun airport(code: String): Airport? {
        airportCache[code]?.let { return it }
        if (code in missing) return null
        return reference.airport(code)?.also { airportCache[code] = it } ?: run { missing += code; null }
    }

    suspend fun createAndAssign(name: String, flightId: Long): Long = create(name, listOf(flightId))

    /** Creates a trip holding [flightIds] (moving them from any other trip). An empty trip is never stored. */
    suspend fun create(name: String, flightIds: List<Long>): Long {
        require(flightIds.isNotEmpty()) { "A trip needs at least one flight" }
        return db.withTransaction {
            val id = trips.insert(TripEntity(name = name.trim().ifEmpty { "Trip" }))
            flightIds.forEach { flightDao.setTrip(it, id) }
            trips.deleteEmpty()
            id
        }
    }

    suspend fun assign(flightId: Long, tripId: Long?) {
        db.withTransaction {
            flightDao.setTrip(flightId, tripId)
            trips.deleteEmpty()
        }
    }

    suspend fun addFlights(tripId: Long, flightIds: List<Long>) {
        db.withTransaction {
            flightIds.forEach { flightDao.setTrip(it, tripId) }
            trips.deleteEmpty()
        }
    }

    suspend fun rename(tripId: Long, name: String) = trips.rename(tripId, name.trim().ifEmpty { "Trip" })

    /** Deletes the trip only; its flights stay, ungrouped. */
    suspend fun delete(tripId: Long) {
        db.withTransaction {
            flightDao.clearTrip(tripId)
            trips.delete(tripId)
        }
    }
}
