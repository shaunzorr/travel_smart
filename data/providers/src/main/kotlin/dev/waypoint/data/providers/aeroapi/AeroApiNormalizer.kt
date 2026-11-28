package dev.waypoint.data.providers.aeroapi

import dev.waypoint.core.common.time.ZoneResolver
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.InboundFlight
import dev.waypoint.data.providers.AirportDirectory
import dev.waypoint.data.providers.ProviderFlight
import dev.waypoint.data.providers.aeroapi.dto.AeroAirport
import dev.waypoint.data.providers.aeroapi.dto.AeroFlight
import dev.waypoint.data.providers.aeroapi.dto.AeroScheduled
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * AeroAPI JSON → our models. Status is derived from the out/off/on/in timestamps and flags
 * rather than AeroAPI's free-text `status` ("En Route / Delayed"), which is for display only.
 *
 * Gate times (out/in) are preferred over runway times (off/on) for departure/arrival because
 * that is what airlines publish and what the passenger experiences.
 */
internal class AeroApiNormalizer(private val directory: AirportDirectory) {

    suspend fun flight(dto: AeroFlight): ProviderFlight? {
        val origin = airport(dto.origin) ?: return null
        val destination = airport(dto.destination) ?: return null
        val status = status(dto)
        return ProviderFlight(
            providerId = AeroApiProvider.ID,
            providerFlightId = dto.faFlightId,
            ident = identOf(dto) ?: return null,
            operatingIdent = dto.identIata ?: dto.ident,
            codeshares = dto.codesharesIata.ifEmpty { dto.codeshares },
            origin = origin,
            destination = destination,
            live = FlightLiveData(
                status = status,
                departure = departureTimes(dto),
                arrival = arrivalTimes(dto),
                actualTakeoff = time(dto.actualOff),
                actualLanding = time(dto.actualOn),
                departureTerminal = dto.terminalOrigin.clean(),
                departureGate = dto.gateOrigin.clean(),
                arrivalTerminal = dto.terminalDestination.clean(),
                arrivalGate = dto.gateDestination.clean(),
                baggageBelt = dto.baggageClaim.clean(),
                aircraftType = dto.aircraftType.clean(),
                registration = dto.registration.clean(),
                divertedTo = if (dto.diverted) destination.code else null,
                inbound = null,
            ),
            inboundProviderFlightId = dto.inboundFaFlightId.clean(),
            scheduleOnly = false,
        )
    }

    suspend fun scheduled(dto: AeroScheduled): ProviderFlight? {
        val origin = directoryPoint(dto.originIata, dto.originIcao, dto.origin) ?: return null
        val destination = directoryPoint(dto.destinationIata, dto.destinationIcao, dto.destination) ?: return null
        val ident = FlightIdentParser.parse(dto.identIata ?: dto.ident) ?: return null
        val operating = dto.actualIdentIata ?: dto.actualIdent
        return ProviderFlight(
            providerId = AeroApiProvider.ID,
            providerFlightId = dto.faFlightId.clean(),
            ident = ident,
            operatingIdent = operating,
            codeshares = emptyList(),
            origin = origin,
            destination = destination,
            live = FlightLiveData(
                status = FlightStatus.SCHEDULED,
                departure = EventTimes(time(dto.scheduledOut)),
                arrival = EventTimes(time(dto.scheduledIn)),
                aircraftType = dto.aircraftType.clean(),
            ),
            inboundProviderFlightId = null,
            scheduleOnly = true,
        )
    }

    fun inbound(dto: AeroFlight): InboundFlight = InboundFlight(
        ident = dto.identIata ?: dto.ident,
        providerFlightId = dto.faFlightId,
        originCode = dto.origin?.codeIata ?: dto.origin?.code,
        originCity = dto.origin?.city,
        status = status(dto),
        departure = departureTimes(dto),
        arrival = arrivalTimes(dto),
    )

    /**
     * Gate (out) times, falling back to runway (off) times. A runway estimate is never compared
     * with a gate schedule as-is: it's shifted back by the scheduled taxi time, otherwise
     * normal taxiing (~15 min) shows up as a "delay".
     */
    internal fun departureTimes(dto: AeroFlight): EventTimes {
        val sOut = time(dto.scheduledOut)
        val sOff = time(dto.scheduledOff)
        val taxi = if (sOut != null && sOff != null) Duration.between(sOut, sOff) else Duration.ZERO
        val est = time(dto.estimatedOut) ?: time(dto.estimatedOff)?.let { if (sOut != null) it.minus(taxi) else it }
        return EventTimes(scheduled = sOut ?: sOff, estimated = est, actual = time(dto.actualOut) ?: time(dto.actualOff))
    }

    internal fun arrivalTimes(dto: AeroFlight): EventTimes {
        val sIn = time(dto.scheduledIn)
        val sOn = time(dto.scheduledOn)
        val taxi = if (sIn != null && sOn != null) Duration.between(sOn, sIn) else Duration.ZERO
        val est = time(dto.estimatedIn) ?: time(dto.estimatedOn)?.let { if (sIn != null) it.plus(taxi) else it }
        return EventTimes(scheduled = sIn ?: sOn, estimated = est, actual = time(dto.actualIn) ?: time(dto.actualOn))
    }

    fun status(dto: AeroFlight): FlightStatus = when {
        dto.cancelled -> FlightStatus.CANCELLED
        dto.diverted -> FlightStatus.DIVERTED
        dto.actualIn != null -> FlightStatus.ARRIVED
        dto.actualOn != null -> FlightStatus.LANDED
        dto.actualOff != null -> FlightStatus.EN_ROUTE
        dto.actualOut != null -> FlightStatus.DEPARTED
        isDelayed(dto) -> FlightStatus.DELAYED
        dto.status?.contains("unknown", ignoreCase = true) == true -> FlightStatus.UNKNOWN
        else -> FlightStatus.SCHEDULED
    }

    /**
     * DELAYED means the departure is late. AeroAPI's free-text "Delayed" also covers late
     * arrivals, so it's only trusted when there are no times to compare.
     */
    private fun isDelayed(dto: AeroFlight): Boolean {
        val d = departureTimes(dto)
        if (d.scheduled != null && d.estimated != null) return Duration.between(d.scheduled, d.estimated) >= DELAYED_STATUS_THRESHOLD
        return dto.status?.contains("delayed", ignoreCase = true) == true
    }

    private fun identOf(dto: AeroFlight): FlightIdent? {
        val number = dto.flightNumber
        if (number != null && (dto.operatorIata != null || dto.operatorIcao != null)) {
            return FlightIdent(dto.operatorIata, dto.operatorIcao, number.trimStart('0').ifEmpty { "0" })
        }
        return FlightIdentParser.parse(dto.identIata ?: dto.ident)
    }

    private suspend fun airport(a: AeroAirport?): AirportPoint? {
        if (a == null) return null
        val known = directoryPoint(a.codeIata, a.codeIcao, a.code)
        val zone = ZoneResolver.resolve(a.timezone) ?: known?.timeZone ?: return null
        return AirportPoint(
            iata = a.codeIata ?: known?.iata,
            icao = a.codeIcao ?: known?.icao,
            name = a.name ?: known?.name,
            city = a.city ?: known?.city,
            timeZone = zone,
        )
    }

    private suspend fun directoryPoint(vararg codes: String?): AirportPoint? {
        for (c in codes) {
            if (c.isNullOrBlank()) continue
            directory.point(c.uppercase())?.let { return it }
        }
        return null
    }

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != "-" }

    companion object {
        /** AeroAPI itself labels ≥ 15 min as delayed; DELAY *events* use the user's own threshold. */
        val DELAYED_STATUS_THRESHOLD: Duration = Duration.ofMinutes(15)

        fun time(s: String?): Instant? = try {
            s?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
