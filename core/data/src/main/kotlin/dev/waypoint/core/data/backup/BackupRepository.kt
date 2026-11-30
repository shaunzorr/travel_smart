package dev.waypoint.core.data.backup

import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.common.time.ZoneResolver
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.WaypointDatabase
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.database.user.entity.TripEntity
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightNotificationPrefs
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.Profile
import dev.waypoint.core.model.ProviderRefs
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.model.SeatTypeSource
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StayKind
import dev.waypoint.core.model.TrackingBaseline
import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

data class ImportSummary(val added: Int, val skippedDuplicates: Int, val trips: Int, val stays: Int = 0, val documents: Int = 0)

/** Builds and restores [BackupDocument]s. Restore merges: existing flights are never overwritten. */
@Singleton
class BackupRepository @Inject constructor(
    private val db: WaypointDatabase,
    private val clock: AppClock,
    private val tracking: Provider<TrackingController>,
) {
    suspend fun export(password: CharArray): ByteArray = BackupCodec.encode(snapshot(), password)

    fun decode(bytes: ByteArray, password: CharArray) = BackupCodec.decode(bytes, password)

    suspend fun snapshot(): BackupDocument {
        val flights = db.flightDao().getAll().map { it.toModel() }
        return BackupDocument(
            createdAtEpochMs = clock.now().toEpochMilli(),
            trips = db.tripDao().getAll().map { BTrip(it.id, it.name) },
            flights = flights.map { f ->
                f.toBackup(db.bookingDao().get(f.id)?.toModel(), db.eventDao().forFlight(f.id))
            },
            profile = db.profileDao().get()?.toModel()?.let { BProfile(it.homeAirportCode, it.homeTimeZone?.id, it.passportExpiry?.toString()) },
            stays = db.stayDao().getAll().map { it.toModel().toBackup() },
            plans = db.planDao().getAll().map { it.toModel().toBackup() },
            documents = db.documentDao().getAll().map { it.toModel().toBackup() },
            checklist = db.checklistDao().getAll().map { it.toModel().toBackup() },
        )
    }

    suspend fun restore(doc: BackupDocument): ImportSummary {
        var added = 0
        var skipped = 0
        var staysAdded = 0
        var docsAdded = 0
        db.withTransaction {
            val flightIds = HashMap<Long, Long>()
            val stayIds = HashMap<Long, Long>()
            val existing = db.flightDao().getAll().map { dedupeKey(it.toModel()) }.toMutableSet()
            val existingTrips = db.tripDao().getAll().associateBy { it.name }
            val tripIds = doc.trips.associate { t ->
                t.id to (existingTrips[t.name]?.id ?: db.tripDao().insert(TripEntity(name = t.name)))
            }
            for (b in doc.flights) {
                val f = b.toModel(tripIds[b.tripId]) ?: continue
                if (!existing.add(dedupeKey(f))) { skipped++; continue }
                val id = db.flightDao().insert(f.toEntity())
                if (b.id != 0L) flightIds[b.id] = id
                b.booking?.let { db.bookingDao().upsert(it.toModel(id).toEntity()) }
                if (b.events.isNotEmpty()) {
                    db.eventDao().insertAll(
                        b.events.mapNotNull { e ->
                            val type = FlightEventType.entries.firstOrNull { it.name == e.type } ?: return@mapNotNull null
                            EventEntity(flightId = id, type = type, occurredAt = Instant.ofEpochMilli(e.occurredAt), oldValue = e.oldValue, newValue = e.newValue, message = e.message, notified = true)
                        },
                    )
                }
                added++
            }
            val existingStays = db.stayDao().getAll().map { listOf(it.tripId, it.name, it.checkIn, it.checkOut).joinToString("|") }.toMutableSet()
            for (b in doc.stays) {
                val stay = b.toModel(tripIds[b.tripId] ?: continue) ?: continue
                if (!existingStays.add(listOf(stay.tripId, stay.name, stay.checkIn, stay.checkOut).joinToString("|"))) continue
                val newId = db.stayDao().insert(stay.toEntity())
                if (b.id != 0L) stayIds[b.id] = newId
                staysAdded++
            }
            // Plans, documents and lists only come with a newly restored trip's content: re-importing
            // the same file must not duplicate them.
            val freshTrips = doc.trips.filter { t -> existingTrips[t.name] == null }.mapNotNull { tripIds[it.id] }.toSet()
            val planIds = HashMap<Long, Long>()
            for (b in doc.plans) {
                val tripId = tripIds[b.tripId]?.takeIf { it in freshTrips } ?: continue
                b.toModel(tripId)?.let { planIds[b.id] = db.planDao().insert(it.toEntity()) }
            }
            for (b in doc.documents) {
                val flight = b.flightId?.let { flightIds[it] }
                val trip = b.tripId?.let { tripIds[it] }?.takeIf { it in freshTrips }
                if (flight == null && trip == null) continue
                val d = b.toModel(trip, flight, b.stayId?.let { stayIds[it] }, b.planId?.let { planIds[it] }) ?: continue
                db.documentDao().insert(d.toEntity())
                docsAdded++
            }
            db.checklistDao().insertAll(
                doc.checklist.mapNotNull { c -> tripIds[c.tripId]?.takeIf { it in freshTrips }?.let { c.toModel(it).toEntity() } },
            )
            if (db.profileDao().get() == null) {
                doc.profile?.let { p ->
                    db.profileDao().upsert(Profile(p.homeAirportCode, ZoneResolver.resolve(p.homeTimeZone), p.passportExpiry?.let(LocalDate::parse)).toEntity())
                }
            }
        }
        tracking.get().reschedule()
        return ImportSummary(added, skipped, doc.trips.size, staysAdded, docsAdded)
    }

    private fun dedupeKey(f: Flight) = listOf(f.ident?.display, f.localDepartureDate, f.origin.code, f.destination.code).joinToString("|")

    private fun Flight.toBackup(booking: Booking?, events: List<EventEntity>) = BFlight(
        tripId = tripId,
        id = id,
        airlineIata = ident?.airlineIata, airlineIcao = ident?.airlineIcao, flightNumber = ident?.number,
        operatingIdent = operatingIdent, codeshares = codeshares,
        localDepartureDate = localDepartureDate.toString(),
        origin = origin.toBackup(), destination = destination.toBackup(),
        status = live.status.name,
        depScheduled = live.departure.scheduled?.toEpochMilli(), depEstimated = live.departure.estimated?.toEpochMilli(), depActual = live.departure.actual?.toEpochMilli(),
        arrScheduled = live.arrival.scheduled?.toEpochMilli(), arrEstimated = live.arrival.estimated?.toEpochMilli(), arrActual = live.arrival.actual?.toEpochMilli(),
        actualTakeoff = live.actualTakeoff?.toEpochMilli(), actualLanding = live.actualLanding?.toEpochMilli(),
        depTerminal = live.departureTerminal, depGate = live.departureGate, arrTerminal = live.arrivalTerminal, arrGate = live.arrivalGate,
        baggageBelt = live.baggageBelt, aircraftType = live.aircraftType, registration = live.registration, divertedTo = live.divertedTo,
        providerId = providerRefs.providerId, providerFlightId = providerRefs.providerFlightId,
        lastPolledAt = lastPolledAt?.toEpochMilli(), catchUpPolledAt = catchUpPolledAt?.toEpochMilli(),
        isManualEntry = isManualEntry, isHistorical = isHistorical, createdAt = createdAt.toEpochMilli(),
        booking = booking?.let {
            BBooking(it.bookingReference, it.seat, it.cabinClass.name, it.seatType.name, it.seatTypeSource.name, it.checkInOpensAt?.toEpochMilli(), it.notes,
                it.notifications.changes, it.notifications.inboundWarnings, it.notifications.liveNotification, it.leaveBufferMinutes, it.driveMinutes)
        },
        events = events.map { BEvent(it.type.name, it.occurredAt.toEpochMilli(), it.oldValue, it.newValue, it.message) },
    )

    private fun Stay.toBackup() = BStay(
        tripId, id, kind.name, name, address, checkIn.toString(), checkOut.toString(), checkInTime?.toString(), checkOutTime?.toString(),
        timeZone.id, confirmation, phone, link, notes, createdAt.toEpochMilli(),
    )

    private fun BStay.toModel(tripId: Long): Stay? = runCatching {
        Stay(
            tripId = tripId,
            kind = StayKind.entries.firstOrNull { it.name == kind } ?: StayKind.OTHER,
            name = name, address = address,
            checkIn = LocalDate.parse(checkIn), checkOut = LocalDate.parse(checkOut),
            checkInTime = checkInTime?.let(LocalTime::parse), checkOutTime = checkOutTime?.let(LocalTime::parse),
            timeZone = ZoneResolver.resolveOrUtc(timeZone),
            confirmation = confirmation, phone = phone, link = link, notes = notes,
            createdAt = Instant.ofEpochMilli(createdAt),
        )
    }.getOrNull()

    private fun AirportPoint.toBackup() = BAirport(iata, icao, name, city, timeZone.id)

    private fun BAirport.toModel() = AirportPoint(iata, icao, name, city, ZoneResolver.resolveOrUtc(timeZone))

    private fun ms(v: Long?) = v?.let(Instant::ofEpochMilli)

    private fun BFlight.toModel(tripId: Long?): Flight? {
        val ident = flightNumber?.let { n -> if (airlineIata != null || airlineIcao != null) FlightIdent(airlineIata, airlineIcao, n) else null }
        return Flight(
            tripId = tripId,
            ident = ident,
            operatingIdent = operatingIdent,
            codeshares = codeshares,
            localDepartureDate = runCatching { LocalDate.parse(localDepartureDate) }.getOrNull() ?: return null,
            origin = origin.toModel(),
            destination = destination.toModel(),
            live = FlightLiveData(
                status = FlightStatus.entries.firstOrNull { it.name == status } ?: FlightStatus.UNKNOWN,
                departure = EventTimes(ms(depScheduled), ms(depEstimated), ms(depActual)),
                arrival = EventTimes(ms(arrScheduled), ms(arrEstimated), ms(arrActual)),
                actualTakeoff = ms(actualTakeoff), actualLanding = ms(actualLanding),
                departureTerminal = depTerminal, departureGate = depGate, arrivalTerminal = arrTerminal, arrivalGate = arrGate,
                baggageBelt = baggageBelt, aircraftType = aircraftType, registration = registration, divertedTo = divertedTo,
            ),
            providerRefs = ProviderRefs(providerId, providerFlightId),
            baseline = TrackingBaseline(),
            lastPolledAt = ms(lastPolledAt),
            catchUpPolledAt = ms(catchUpPolledAt),
            isManualEntry = isManualEntry,
            isHistorical = isHistorical,
            createdAt = ms(createdAt) ?: clock.now(),
        )
    }

    private fun BBooking.toModel(flightId: Long) = Booking(
        flightId = flightId,
        bookingReference = bookingReference, seat = seat,
        cabinClass = CabinClass.entries.firstOrNull { it.name == cabinClass } ?: CabinClass.UNKNOWN,
        seatType = SeatType.entries.firstOrNull { it.name == seatType } ?: SeatType.UNKNOWN,
        seatTypeSource = SeatTypeSource.entries.firstOrNull { it.name == seatTypeSource } ?: SeatTypeSource.INFERRED,
        checkInOpensAt = ms(checkInOpensAt), notes = notes,
        notifications = FlightNotificationPrefs(notifyChanges, notifyInbound, notifyLive),
        leaveBufferMinutes = leaveBufferMinutes, driveMinutes = driveMinutes,
    )
}
