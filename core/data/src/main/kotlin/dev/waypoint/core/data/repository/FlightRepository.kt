package dev.waypoint.core.data.repository

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.map
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.dao.BookingDao
import dev.waypoint.core.database.user.dao.EventDao
import dev.waypoint.core.database.user.dao.FlightDao
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.domain.seat.SeatTypeInference
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.model.SeatTypeSource
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightCandidate
import dev.waypoint.core.model.FlightEvent
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.TrackingBaseline
import dev.waypoint.data.providers.FlightDataProvider
import dev.waypoint.data.providers.ProviderFlight
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class FlightRepository @Inject constructor(
    private val flightDao: FlightDao,
    private val bookingDao: BookingDao,
    private val eventDao: EventDao,
    private val provider: FlightDataProvider,
    private val clock: AppClock,
    private val reference: ReferenceRepository,
    // Provider<> breaks the cycle: tracking reads flights via this repository.
    private val tracking: Provider<TrackingController>,
) {
    fun observeFlights(): Flow<List<FlightWithBooking>> =
        combine(flightDao.observeAll(), bookingDao.observeAll()) { flights, bookings ->
            val byFlight = bookings.associateBy { it.flightId }
            flights.map { FlightWithBooking(it.toModel(), byFlight[it.id]?.toModel()) }
        }

    fun observeFlight(id: Long): Flow<FlightWithBooking?> =
        combine(flightDao.observe(id), bookingDao.observe(id)) { f, b -> f?.let { FlightWithBooking(it.toModel(), b?.toModel()) } }

    fun observeEvents(flightId: Long): Flow<List<FlightEvent>> =
        eventDao.observeForFlight(flightId).map { list -> list.map { it.toModel() } }

    suspend fun get(id: Long): Flight? = flightDao.get(id)?.toModel()

    /** Lookup for the add-flight flow. Costs one (sometimes two) API calls. */
    suspend fun search(flightNumber: String, localDate: LocalDate): Outcome<List<FlightCandidate>> {
        val ident = FlightIdentParser.parse(flightNumber) ?: return Outcome.Failure(AppError.Parse("Not a flight number"))
        return provider.search(ident, localDate).map { list -> list.map { it.toCandidate() } }
    }

    suspend fun addFromCandidate(candidate: FlightCandidate, localDate: LocalDate, booking: Booking?): Long {
        val flight = Flight(
            ident = candidate.ident,
            operatingIdent = candidate.operatingIdent,
            codeshares = candidate.codeshares,
            localDepartureDate = localDate,
            origin = candidate.origin,
            destination = candidate.destination,
            live = candidate.live,
            providerRefs = dev.waypoint.core.model.ProviderRefs(candidate.providerId, candidate.providerFlightId),
            baseline = TrackingBaseline(candidate.live.departure.best, candidate.live.arrival.best),
            lastPolledAt = clock.now(),
            createdAt = clock.now(),
        )
        return insert(flight, booking)
    }

    suspend fun addManual(input: ManualFlightInput, booking: Booking?): Long {
        val live = dev.waypoint.core.model.FlightLiveData(
            status = dev.waypoint.core.model.FlightStatus.SCHEDULED,
            departure = dev.waypoint.core.model.EventTimes(input.scheduledDeparture),
            arrival = dev.waypoint.core.model.EventTimes(input.scheduledArrival),
        )
        val flight = Flight(
            ident = input.ident,
            localDepartureDate = input.localDate,
            origin = input.origin,
            destination = input.destination,
            live = live,
            baseline = TrackingBaseline(input.scheduledDeparture, input.scheduledArrival),
            isManualEntry = true,
            createdAt = clock.now(),
        )
        return insert(flight, booking)
    }

    private suspend fun insert(flight: Flight, booking: Booking?): Long {
        val id = flightDao.insert(flight.toEntity())
        booking?.let { bookingDao.upsert(withSeatType(it.copy(flightId = id), flight.live.aircraftType).toEntity()) }
        tracking.get().reschedule()
        return id
    }

    suspend fun saveBooking(booking: Booking) {
        val type = flightDao.get(booking.flightId)?.live?.aircraftType
        bookingDao.upsert(withSeatType(booking, type).toEntity())
        tracking.get().reschedule() // notification prefs may have changed
    }

    suspend fun delete(id: Long) {
        flightDao.delete(id)
        tracking.get().reschedule()
    }

    /** User-set seat types win; otherwise infer from seat letter + the aircraft's typical layout. */
    private suspend fun withSeatType(booking: Booking, aircraftType: String?): Booking {
        if (booking.seatTypeSource == SeatTypeSource.USER) return booking
        val seat = booking.seat ?: return booking.copy(seatType = SeatType.UNKNOWN)
        val layout = reference.aircraftType(aircraftType)?.layout
        return booking.copy(seatType = SeatTypeInference.infer(seat, layout), seatTypeSource = SeatTypeSource.INFERRED)
    }

    suspend fun markNotified(eventIds: List<Long>) {
        if (eventIds.isNotEmpty()) eventDao.markNotified(eventIds)
    }

    suspend fun trackable(): List<FlightWithBooking> {
        val cutoff = clock.now().minus(dev.waypoint.core.domain.polling.PollingTable.BELT_POLL_WINDOW).toEpochMilli()
        return flightDao.getTrackable(cutoff).map { FlightWithBooking(it.toModel(), bookingDao.get(it.id)?.toModel()) }
    }
}

data class ManualFlightInput(
    val ident: FlightIdent,
    val localDate: LocalDate,
    val origin: dev.waypoint.core.model.AirportPoint,
    val destination: dev.waypoint.core.model.AirportPoint,
    val scheduledDeparture: java.time.Instant,
    val scheduledArrival: java.time.Instant,
)

internal fun ProviderFlight.toCandidate() = FlightCandidate(
    providerId = providerId,
    providerFlightId = providerFlightId,
    ident = ident,
    operatingIdent = operatingIdent,
    codeshares = codeshares,
    origin = origin,
    destination = destination,
    live = live,
    scheduleOnly = scheduleOnly,
)
