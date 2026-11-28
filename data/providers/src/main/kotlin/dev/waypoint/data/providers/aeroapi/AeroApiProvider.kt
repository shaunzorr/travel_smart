package dev.waypoint.data.providers.aeroapi

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.InboundFlight
import dev.waypoint.data.providers.FlightDataProvider
import dev.waypoint.data.providers.ProviderFlight
import dev.waypoint.data.providers.TrackedFlightRef
import dev.waypoint.data.providers.aeroapi.dto.AeroFlightsResponse
import dev.waypoint.data.providers.aeroapi.dto.AeroSchedulesResponse
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * FlightAware AeroAPI v4.
 *
 * Data windows (documented AeroAPI behaviour):
 *  - `/flights/{ident}` covers roughly 10 days back to 2 days ahead.
 *  - `/schedules/{start}/{end}` covers timetables further out (no gates/tail/inbound).
 * A search window of origin-local date ±1 day in UTC is requested and then filtered to the
 * exact local date, because a 23:55 Perth departure is 15:55Z the same day but a 00:30 one
 * is the previous UTC day.
 */
internal class AeroApiProvider(
    private val client: AeroApiClient,
    private val normalizer: AeroApiNormalizer,
    private val clock: AppClock,
) : FlightDataProvider {

    override val id: String = ID

    override suspend fun search(ident: FlightIdent, localDate: LocalDate): Outcome<List<ProviderFlight>> {
        val windowStart = localDate.minusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
        val windowEnd = localDate.plusDays(2).atStartOfDay().toInstant(ZoneOffset.UTC)
        val now = clock.now()
        val liveFrom = now.minus(PAST_HORIZON)
        val liveTo = now.plus(FUTURE_HORIZON)
        val useLive = windowEnd.isAfter(liveFrom) && windowStart.isBefore(liveTo)

        val candidates = if (useLive) {
            when (val r = flightsByIdent(ident, maxOf(windowStart, liveFrom), minOf(windowEnd, liveTo))) {
                is Outcome.Success -> r.value.ifEmpty { null }
                is Outcome.Failure -> return r
            }
        } else {
            null
        } ?: when (val r = schedules(ident, windowStart, windowEnd)) {
            is Outcome.Success -> r.value
            is Outcome.Failure -> return r
        }

        val onDate = candidates.filter { f ->
            val dep = f.live.departure.scheduled ?: return@filter false
            dep.atZone(f.origin.timeZone).toLocalDate() == localDate
        }
        return Outcome.Success(onDate.map { it.copy(ident = ident, operatingIdent = it.operatingIdent?.takeIf { op -> op != ident.display }) })
    }

    override suspend fun status(ref: TrackedFlightRef, preferSchedule: Boolean): Outcome<ProviderFlight?> {
        val now = clock.now()
        val departureSoon = ref.scheduledDeparture?.let { it.isBefore(now.plus(FUTURE_HORIZON)) } ?: true
        if (!preferSchedule && departureSoon && ref.providerFlightId != null) {
            when (val r = flightById(ref.providerFlightId)) {
                is Outcome.Success -> r.value?.let { return Outcome.Success(it.withIdent(ref)) }
                is Outcome.Failure -> if (r.error != AppError.NotFound) return r
            }
        }
        return when (val r = search(ref.ident, ref.localDate)) {
            is Outcome.Failure -> r
            is Outcome.Success -> Outcome.Success(pickMatch(r.value, ref))
        }
    }

    override val historyLookupCostUsd: Double = AeroApiCosts.HISTORY

    override fun isWithinLiveWindow(localDate: LocalDate): Boolean {
        val dayEnd = localDate.plusDays(2).atStartOfDay().toInstant(ZoneOffset.UTC)
        return dayEnd.isAfter(clock.now().minus(PAST_HORIZON))
    }

    override suspend fun history(ident: FlightIdent, localDate: LocalDate): Outcome<List<ProviderFlight>> {
        val start = localDate.minusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
        val end = localDate.plusDays(2).atStartOfDay().toInstant(ZoneOffset.UTC)
        val r = client.get(
            AeroApiEndpoint.HISTORY,
            listOf("history", "flights", ident.providerQuery),
            mapOf("ident_type" to "designator", "start" to start.toString(), "end" to end.toString()),
            AeroFlightsResponse.serializer(),
        )
        val all = when (r) {
            is Outcome.Failure -> return if (r.error == AppError.NotFound) Outcome.Success(emptyList()) else r
            is Outcome.Success -> r.value.flights.mapNotNull { normalizer.flight(it) }
        }
        return Outcome.Success(
            all.filter { f -> f.live.departure.scheduled?.atZone(f.origin.timeZone)?.toLocalDate() == localDate }
                .map { it.copy(ident = ident, operatingIdent = it.operatingIdent?.takeIf { op -> op != ident.display }) },
        )
    }

    override suspend fun inbound(inboundProviderFlightId: String): Outcome<InboundFlight?> {
        val r = client.get(
            AeroApiEndpoint.FLIGHTS_FA_ID,
            listOf("flights", inboundProviderFlightId),
            mapOf("ident_type" to "fa_flight_id"),
            AeroFlightsResponse.serializer(),
        )
        return when (r) {
            is Outcome.Failure -> if (r.error == AppError.NotFound) Outcome.Success(null) else r
            is Outcome.Success -> Outcome.Success(r.value.flights.firstOrNull()?.let(normalizer::inbound))
        }
    }

    private suspend fun flightById(faFlightId: String): Outcome<ProviderFlight?> {
        val r = client.get(
            AeroApiEndpoint.FLIGHTS_FA_ID,
            listOf("flights", faFlightId),
            mapOf("ident_type" to "fa_flight_id"),
            AeroFlightsResponse.serializer(),
        )
        return when (r) {
            is Outcome.Failure -> r
            is Outcome.Success -> Outcome.Success(r.value.flights.firstOrNull()?.let { normalizer.flight(it) })
        }
    }

    private suspend fun flightsByIdent(ident: FlightIdent, start: Instant, end: Instant): Outcome<List<ProviderFlight>> {
        val r = client.get(
            AeroApiEndpoint.FLIGHTS_IDENT,
            listOf("flights", ident.providerQuery),
            mapOf(
                "ident_type" to "designator",
                "start" to start.truncatedTo(ChronoUnit.SECONDS).toString(),
                "end" to end.truncatedTo(ChronoUnit.SECONDS).toString(),
            ),
            AeroFlightsResponse.serializer(),
        )
        return when (r) {
            is Outcome.Failure -> if (r.error == AppError.NotFound) Outcome.Success(emptyList()) else r
            is Outcome.Success -> Outcome.Success(r.value.flights.mapNotNull { normalizer.flight(it) })
        }
    }

    private suspend fun schedules(ident: FlightIdent, start: Instant, end: Instant): Outcome<List<ProviderFlight>> {
        val r = client.get(
            AeroApiEndpoint.SCHEDULES,
            listOf("schedules", start.toString().substring(0, 10), end.toString().substring(0, 10)),
            mapOf(
                "airline" to (ident.airlineIcao ?: ident.airlineIata!!),
                "flight_number" to ident.number,
            ),
            AeroSchedulesResponse.serializer(),
        )
        return when (r) {
            is Outcome.Failure -> if (r.error == AppError.NotFound) Outcome.Success(emptyList()) else r
            is Outcome.Success -> Outcome.Success(r.value.scheduled.mapNotNull { normalizer.scheduled(it) })
        }
    }

    private fun ProviderFlight.withIdent(ref: TrackedFlightRef) =
        copy(ident = ref.ident, operatingIdent = operatingIdent?.takeIf { it != ref.ident.display })

    /** Same origin, closest scheduled departure — survives retimes and codeshare duplicates. */
    private fun pickMatch(candidates: List<ProviderFlight>, ref: TrackedFlightRef): ProviderFlight? {
        val sameOrigin = candidates.filter { ref.originCode == null || it.origin.iata == ref.originCode || it.origin.icao == ref.originCode }
            .ifEmpty { candidates }
        val target = ref.scheduledDeparture ?: return sameOrigin.firstOrNull()
        return sameOrigin.minByOrNull { c ->
            c.live.departure.scheduled?.let { Duration.between(it, target).abs().toMinutes() } ?: Long.MAX_VALUE
        }
    }

    companion object {
        const val ID = "aeroapi"
        val PAST_HORIZON: Duration = Duration.ofDays(10)
        val FUTURE_HORIZON: Duration = Duration.ofHours(48)
    }
}
