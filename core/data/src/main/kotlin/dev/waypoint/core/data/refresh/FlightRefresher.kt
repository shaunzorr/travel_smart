package dev.waypoint.core.data.refresh

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.dao.FlightDao
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.datastore.SettingsStore
import dev.waypoint.core.domain.diff.DiffConfig
import dev.waypoint.core.domain.diff.baselineFrom
import dev.waypoint.core.domain.diff.diffSnapshots
import dev.waypoint.core.domain.polling.PollingTable
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightEvent
import dev.waypoint.core.model.FlightSnapshot
import dev.waypoint.core.model.InboundFlight
import dev.waypoint.core.model.TrackingBaseline
import dev.waypoint.data.providers.FlightDataProvider
import dev.waypoint.data.providers.TrackedFlightRef
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RefreshRequest(
    val preferSchedule: Boolean,
    val includeInbound: Boolean,
)

data class RefreshResult(val flight: Flight, val events: List<FlightEvent>)

/**
 * One poll of one flight: provider → merge → snapshot → diff → atomic persist.
 * Returns the new events (persisted, not yet notified). Serialised so a manual refresh and a
 * background poll can't interleave and double-report the same change.
 */
@Singleton
class FlightRefresher @Inject constructor(
    private val provider: FlightDataProvider,
    private val flightDao: FlightDao,
    private val settings: SettingsStore,
    private val clock: AppClock,
) {
    private val mutex = Mutex()

    suspend fun refresh(flightId: Long, request: RefreshRequest): Outcome<RefreshResult> = mutex.withLock {
        val flight = flightDao.get(flightId)?.toModel() ?: return Outcome.Failure(AppError.NotFound)
        // History entries and number-less flights are never polled.
        val ident = flight.ident?.takeUnless { flight.isHistorical } ?: return Outcome.Failure(AppError.NotFound)
        val now = clock.now()
        val ref = TrackedFlightRef(
            ident = ident,
            localDate = flight.localDepartureDate,
            providerFlightId = flight.providerRefs.providerFlightId,
            originCode = flight.origin.iata ?: flight.origin.icao,
            scheduledDeparture = flight.live.departure.scheduled,
        )

        val fresh = when (val r = provider.status(ref, request.preferSchedule)) {
            is Outcome.Failure -> {
                // Offline: leave lastPolledAt alone so the next opportunity retries promptly.
                if (r.error != AppError.Offline && r.error != AppError.NoApiKey) flightDao.markPolled(flightId, now.toEpochMilli())
                return Outcome.Failure(r.error)
            }
            is Outcome.Success -> r.value
        }
        if (fresh == null) {
            flightDao.markPolled(flightId, now.toEpochMilli())
            return Outcome.Failure(AppError.NotFound)
        }

        var inbound: InboundFlight? = null
        var inboundFetched = false
        val inboundId = fresh.inboundProviderFlightId
        if (request.includeInbound && inboundId != null && !fresh.scheduleOnly) {
            when (val r = provider.inbound(inboundId)) {
                is Outcome.Success -> { inbound = r.value; inboundFetched = true }
                is Outcome.Failure -> Unit // keep the main result; inbound is best-effort
            }
        }

        val live = LiveDataMerge.merge(flight.live, fresh.live, fresh.scheduleOnly, inbound, inboundFetched, inboundId)
        val snapshot = FlightSnapshot(
            flightId = flightId,
            polledAt = now,
            providerId = provider.id,
            data = live,
            flightLabel = flight.label,
            originZone = flight.origin.timeZone,
            destinationZone = flight.destination.timeZone,
        )
        val previous = flightDao.latestSnapshot(flightId)?.toModel()
        val baseline = flight.baseline.takeUnless { it == TrackingBaseline() } ?: baselineFrom(previous)
        val s = settings.current()
        val diff = diffSnapshots(
            prev = previous,
            next = snapshot,
            baseline = baseline,
            config = DiffConfig(
                delayThresholdMinutes = s.delayThresholdMinutes.toLong(),
                minTurnaroundMinutes = s.turnaroundMinutes.toLong(),
                use24HourClock = s.use24HourClock,
            ),
        )

        val expectedArrival = live.arrival.best
        val caughtUp = flight.catchUpPolledAt
            ?: now.takeIf { live.hasLanded || (expectedArrival != null && now.isAfter(expectedArrival.plus(PollingTable.CATCH_UP_GIVE_UP))) }

        val updated = flight.copy(
            live = live,
            operatingIdent = fresh.operatingIdent ?: flight.operatingIdent,
            codeshares = fresh.codeshares.ifEmpty { flight.codeshares },
            providerRefs = flight.providerRefs.copy(
                providerId = provider.id,
                providerFlightId = fresh.providerFlightId ?: flight.providerRefs.providerFlightId,
            ),
            baseline = diff.baseline,
            lastPolledAt = now,
            catchUpPolledAt = caughtUp,
        )
        val events = diff.events.map {
            EventEntity(flightId = flightId, type = it.type, occurredAt = now, oldValue = it.oldValue, newValue = it.newValue, message = it.message, notified = false)
        }
        val ids = flightDao.recordPoll(updated.toEntity(), snapshot.toEntity(), events)
        val persisted = events.zip(ids) { e, id -> e.copy(id = id).toModel() }
        return Outcome.Success(RefreshResult(updated, persisted))
    }
}
