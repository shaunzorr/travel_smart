package dev.waypoint.core.data.repository

import androidx.room.withTransaction
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.WaypointDatabase
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.user.dao.FlightDao
import dev.waypoint.core.database.user.dao.StayDao
import dev.waypoint.core.database.user.dao.TripDao
import dev.waypoint.core.database.user.entity.TripEntity
import dev.waypoint.core.domain.trips.TripPhase
import dev.waypoint.core.domain.trips.TripSummaries
import dev.waypoint.core.domain.trips.TripSummary
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.Trip
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** A trip with its legs and stays; dates derive from both. */
data class TripWithFlights(
    val trip: Trip,
    val flights: List<FlightWithBooking>,
    val stays: List<Stay> = emptyList(),
    val plans: List<dev.waypoint.core.model.Plan> = emptyList(),
) {
    val legs get() = flights.sortedBy { it.flight.live.departure.best }
    val startDate get() = listOfNotNull(legs.firstOrNull()?.flight?.localDepartureDate, stays.minOfOrNull { it.checkIn }, plans.minOfOrNull { it.startDate }).minOrNull()
    val endDate get() = listOfNotNull(
        legs.lastOrNull()?.flight?.let { f -> f.live.arrival.best?.atZone(f.destination.timeZone)?.toLocalDate() ?: f.localDepartureDate },
        stays.maxOfOrNull { it.checkOut },
        plans.maxOfOrNull { it.lastDate },
    ).maxOrNull()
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
    private val stayDao: StayDao,
    private val flights: FlightRepository,
    private val reference: ReferenceRepository,
    private val clock: AppClock,
    private val tracking: javax.inject.Provider<dev.waypoint.core.data.tracking.TrackingController>,
    private val content: TripContentRepository,
) {
    private val airportCache = ConcurrentHashMap<String, Airport>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    fun observeTrips(): Flow<List<TripWithFlights>> = combine(trips.observeAll(), flights.observeFlights(), stayDao.observeAll(), content.observePlans()) { ts, fs, ss, ps ->
        val byTrip = fs.groupBy { it.flight.tripId }
        val staysByTrip = ss.map { it.toModel() }.groupBy { it.tripId }
        val plansByTrip = ps.groupBy { it.tripId }
        ts.map { t -> TripWithFlights(t.toModel(), byTrip[t.id].orEmpty(), staysByTrip[t.id].orEmpty(), plansByTrip[t.id].orEmpty()) }
            .sortedByDescending { it.startDate }
    }

    /** Every trip with its summary: upcoming and in-progress first (soonest first), then past (latest first). */
    fun observeOverviews(): Flow<List<TripOverview>> = observeTrips().map { list ->
        val now = clock.now()
        val all = list.map { overview(it, now) }
        val (past, current) = all.partition { it.summary.phase == TripPhase.COMPLETED || it.summary.phase == TripPhase.EMPTY }
        current.sortedWith(compareBy(nullsLast<java.time.LocalDate>()) { o: TripOverview -> if (o.summary.phase == TripPhase.IN_PROGRESS) java.time.LocalDate.MIN else o.summary.start }) +
            past.sortedByDescending { it.summary.start }
    }

    fun observeOverview(tripId: Long): Flow<TripOverview?> = observeTrips().map { list ->
        list.firstOrNull { it.trip.id == tripId }?.let { overview(it, clock.now()) }
    }

    private suspend fun overview(t: TripWithFlights, now: java.time.Instant): TripOverview {
        val codes = t.flights.flatMap { listOf(it.flight.origin.code, it.flight.destination.code) }.toSet()
        val airports = codes.mapNotNull { airport(it)?.let { a -> it to a } }.toMap()
        return TripOverview(t, TripSummaries.of(t.flights.map { it.flight }, airports::get, now, t.stays, t.plans), airports)
    }

    private suspend fun airport(code: String): Airport? {
        airportCache[code]?.let { return it }
        if (code in missing) return null
        return reference.airport(code)?.also { airportCache[code] = it } ?: run { missing += code; null }
    }

    suspend fun createAndAssign(name: String, flightId: Long): Long = create(name, listOf(flightId))

    /**
     * Creates a trip holding [flightIds] (moving them from other trips; a trip left with nothing
     * is removed). With no flights it starts empty, for a trip planned around stays.
     */
    suspend fun create(name: String, flightIds: List<Long>): Long = db.withTransaction {
        val id = trips.insert(TripEntity(name = name.trim().ifEmpty { "Trip" }))
        flightIds.forEach { move(it, id) }
        id
    }

    suspend fun assign(flightId: Long, tripId: Long?) {
        db.withTransaction { move(flightId, tripId) }
    }

    suspend fun addFlights(tripId: Long, flightIds: List<Long>) {
        db.withTransaction { flightIds.forEach { move(it, tripId) } }
    }

    /** Only the trip a flight leaves can become empty, so only that one is checked. */
    private suspend fun move(flightId: Long, tripId: Long?) {
        val previous = flightDao.get(flightId)?.tripId
        flightDao.setTrip(flightId, tripId)
        if (previous != null && previous != tripId) trips.deleteIfEmpty(previous)
    }

    suspend fun stay(id: Long): Stay? = stayDao.get(id)?.toModel()

    /** Stays you haven't checked out of yet (a day of slack for time zones). */
    suspend fun currentAndUpcomingStays(): List<Stay> =
        stayDao.endingOnOrAfter(java.time.LocalDate.now(clock.zone()).minusDays(1)).map { it.toModel() }

    /** Inserts or updates, then re-plans reminders; returns the stay's id. */
    suspend fun saveStay(stay: Stay): Long {
        val id = if (stay.id == 0L) stayDao.insert(stay.toEntity()) else stay.id.also { stayDao.update(stay.toEntity()) }
        tracking.get().reschedule()
        return id
    }

    suspend fun deleteStay(id: Long) {
        stayDao.delete(id)
        tracking.get().reschedule()
        content.sweepFiles()
    }

    suspend fun rename(tripId: Long, name: String) = trips.rename(tripId, name.trim().ifEmpty { "Trip" })

    /** Deletes the trip with its stays, plans, documents and list; its flights (and their documents) stay, ungrouped. */
    suspend fun delete(tripId: Long) {
        db.withTransaction {
            flightDao.clearTrip(tripId)
            trips.delete(tripId)
        }
        tracking.get().reschedule()
        content.sweepFiles()
    }
}
