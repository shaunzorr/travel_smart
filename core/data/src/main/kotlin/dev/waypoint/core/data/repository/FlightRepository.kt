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
import dev.waypoint.core.domain.booking.BookingFill
import dev.waypoint.core.domain.booking.BookingMerge
import dev.waypoint.core.domain.booking.FlightMatch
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
    private val content: Provider<TripContentRepository>,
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

    /** True when a normal (cheap) lookup still covers [localDate]; otherwise only history lookup can. */
    fun canLookUpLive(localDate: LocalDate): Boolean = provider.isWithinLiveWindow(localDate)

    val historyLookupCostUsd: Double get() = provider.historyLookupCostUsd

    /** Paid history lookup for past flights outside the live window. Ask the user first. */
    suspend fun searchHistory(flightNumber: String, localDate: LocalDate): Outcome<List<FlightCandidate>> {
        val ident = FlightIdentParser.parse(flightNumber) ?: return Outcome.Failure(AppError.Parse("Not a flight number"))
        return provider.history(ident, localDate).map { list -> list.map { it.toCandidate() } }
    }

    /** Every flight that's done (tracked and completed, or logged as history), newest first. */
    fun observeLogbook(): Flow<List<FlightWithBooking>> = observeFlights().map { all ->
        val now = clock.now()
        all.filter { it.flight.isHistorical || it.flight.isCompleted || (it.flight.live.arrival.best?.isBefore(now) == true) }
            .sortedByDescending { it.flight.live.departure.best ?: it.flight.localDepartureDate.atStartOfDay(it.flight.origin.timeZone).toInstant() }
    }

    /** The flight the user already has for this designator/date (and airports when given). */
    suspend fun findExisting(designator: String, localDate: LocalDate, origin: String? = null, destination: String? = null): Flight? =
        flightDao.getAll().map { it.toModel() }.firstOrNull { FlightMatch.matches(it, designator, localDate, origin, destination) }

    /** Fills blanks on an existing flight's booking (never overwrites). */
    suspend fun fillBlanks(flightId: Long, incoming: Booking): BookingFill {
        val existing = bookingDao.get(flightId)?.toModel()
        val fill = BookingMerge.fillBlanks(existing, incoming.copy(flightId = flightId))
        if (fill.changed) saveBooking(fill.booking.copy(flightId = flightId))
        return fill
    }

    private suspend fun mergeIfExisting(designator: String?, localDate: LocalDate, origin: String?, destination: String?, booking: Booking?): AddResult? {
        val existing = designator?.let { findExisting(it, localDate, origin, destination) } ?: return null
        val fill = booking?.let { fillBlanks(existing.id, it) }
        return AddResult(existing.id, existed = true, filled = fill?.filled.orEmpty(), label = existing.label)
    }

    suspend fun addFromCandidate(candidate: FlightCandidate, localDate: LocalDate, booking: Booking?): AddResult {
        mergeIfExisting(candidate.ident.display, localDate, candidate.origin.code, candidate.destination.code, booking)?.let { return it }
        // A lookup for a flight that has already arrived is a logbook entry, not something to track.
        val alreadyFlown = candidate.live.hasLanded || candidate.live.arrival.best?.isBefore(clock.now()) == true
        val flight = Flight(
            isHistorical = alreadyFlown,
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
            catchUpPolledAt = if (alreadyFlown) clock.now() else null,
            createdAt = clock.now(),
        )
        return AddResult(insert(flight, booking), existed = false, label = flight.label)
    }

    /** Logs a past flight for stats. Never polled, costs nothing. */
    suspend fun addPast(input: PastFlightInput, booking: Booking?): AddResult {
        mergeIfExisting(input.ident?.display, input.localDate, input.origin.code, input.destination.code, booking)?.let { return it }
        val live = dev.waypoint.core.model.FlightLiveData(
            status = dev.waypoint.core.model.FlightStatus.ARRIVED,
            departure = dev.waypoint.core.model.EventTimes(input.scheduledDeparture, actual = input.actualDeparture),
            arrival = dev.waypoint.core.model.EventTimes(input.scheduledArrival, actual = input.actualArrival),
            aircraftType = input.aircraftType?.trim()?.uppercase()?.ifEmpty { null },
            registration = input.registration?.trim()?.uppercase()?.ifEmpty { null },
        )
        val flight = Flight(
            ident = input.ident,
            localDepartureDate = input.localDate,
            origin = input.origin,
            destination = input.destination,
            live = live,
            isManualEntry = true,
            isHistorical = true,
            createdAt = clock.now(),
        )
        return AddResult(insert(flight, booking), existed = false, label = flight.label)
    }

    suspend fun addManual(input: ManualFlightInput, booking: Booking?): AddResult {
        mergeIfExisting(input.ident.display, input.localDate, input.origin.code, input.destination.code, booking)?.let { return it }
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
        return AddResult(insert(flight, booking), existed = false, label = flight.label)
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
        content.get().sweepFiles() // its documents were cascade-deleted; drop their files
    }

    /** User-set seat types win; otherwise infer from seat letter + the aircraft's typical layout. */
    private suspend fun withSeatType(booking: Booking, aircraftType: String?): Booking {
        if (booking.seatTypeSource == SeatTypeSource.USER) return booking
        val seat = booking.seat ?: return booking.copy(seatType = SeatType.UNKNOWN)
        val layout = reference.aircraftType(aircraftType)?.layout
        return booking.copy(seatType = SeatTypeInference.infer(seat, layout), seatTypeSource = SeatTypeSource.INFERRED)
    }

    /** "I've taken off" (or GPS takeoff). null clears it. Re-plans tracking (catch-up timing). */
    suspend fun setManualTakeoff(flightId: Long, at: java.time.Instant?) {
        flightDao.setManualTakeoff(flightId, at?.toEpochMilli())
        tracking.get().reschedule()
    }

    suspend fun markNotified(eventIds: List<Long>) {
        if (eventIds.isNotEmpty()) eventDao.markNotified(eventIds)
    }

    suspend fun trackable(): List<FlightWithBooking> {
        val cutoff = clock.now().minus(dev.waypoint.core.domain.polling.PollingTable.BELT_POLL_WINDOW).toEpochMilli()
        return flightDao.getTrackable(cutoff).map { FlightWithBooking(it.toModel(), bookingDao.get(it.id)?.toModel()) }
    }
}

/** Outcome of adding a flight: a new one, or an existing one whose blanks were filled. */
data class AddResult(val flightId: Long, val existed: Boolean, val filled: List<String> = emptyList(), val label: String = "") {
    /** User-facing note when nothing new was created, e.g. "Already had PR224 — added seat 45J". */
    val notice: String? get() = if (!existed) null else
        "Already had $label" + if (filled.isEmpty()) " — nothing new to add" else " — added ${filled.joinToString(", ")}"
}

/** A past flight typed in by hand. Times are optional; stats estimate duration from distance when missing. */
data class PastFlightInput(
    val ident: FlightIdent?,
    val localDate: LocalDate,
    val origin: dev.waypoint.core.model.AirportPoint,
    val destination: dev.waypoint.core.model.AirportPoint,
    val scheduledDeparture: java.time.Instant? = null,
    val scheduledArrival: java.time.Instant? = null,
    val actualDeparture: java.time.Instant? = null,
    val actualArrival: java.time.Instant? = null,
    val aircraftType: String? = null,
    val registration: String? = null,
)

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
