package dev.waypoint.core.database.mapper

import dev.waypoint.core.database.user.entity.AirportPointEmbedded
import dev.waypoint.core.database.user.entity.FlightEntity
import dev.waypoint.core.database.user.entity.InboundEmbedded
import dev.waypoint.core.database.user.entity.LiveDataEmbedded
import dev.waypoint.core.database.user.entity.SnapshotEntity
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightSnapshot
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.InboundFlight
import dev.waypoint.core.model.ProviderRefs
import dev.waypoint.core.model.TrackingBaseline

fun AirportPointEmbedded.toModel() = AirportPoint(iata, icao, name, city, timeZone)
fun AirportPoint.toEmbedded() = AirportPointEmbedded(iata, icao, name, city, timeZone)

fun InboundEmbedded.toModel(): InboundFlight? {
    val id = ident ?: return null
    return InboundFlight(
        ident = id,
        providerFlightId = providerFlightId,
        originCode = originCode,
        originCity = originCity,
        status = status ?: FlightStatus.UNKNOWN,
        departure = EventTimes(depScheduled, depEstimated, depActual),
        arrival = EventTimes(arrScheduled, arrEstimated, arrActual),
    )
}

fun InboundFlight.toEmbedded() = InboundEmbedded(
    ident = ident,
    providerFlightId = providerFlightId,
    originCode = originCode,
    originCity = originCity,
    status = status,
    depScheduled = departure.scheduled,
    depEstimated = departure.estimated,
    depActual = departure.actual,
    arrScheduled = arrival.scheduled,
    arrEstimated = arrival.estimated,
    arrActual = arrival.actual,
)

fun LiveDataEmbedded.toModel() = FlightLiveData(
    status = status,
    departure = EventTimes(depScheduled, depEstimated, depActual),
    arrival = EventTimes(arrScheduled, arrEstimated, arrActual),
    actualTakeoff = actualTakeoff,
    actualLanding = actualLanding,
    departureTerminal = depTerminal,
    departureGate = depGate,
    arrivalTerminal = arrTerminal,
    arrivalGate = arrGate,
    baggageBelt = baggageBelt,
    aircraftType = aircraftType,
    registration = registration,
    divertedTo = divertedTo,
    inbound = inbound?.toModel(),
)

fun FlightLiveData.toEmbedded() = LiveDataEmbedded(
    status = status,
    depScheduled = departure.scheduled,
    depEstimated = departure.estimated,
    depActual = departure.actual,
    arrScheduled = arrival.scheduled,
    arrEstimated = arrival.estimated,
    arrActual = arrival.actual,
    actualTakeoff = actualTakeoff,
    actualLanding = actualLanding,
    depTerminal = departureTerminal,
    depGate = departureGate,
    arrTerminal = arrivalTerminal,
    arrGate = arrivalGate,
    baggageBelt = baggageBelt,
    aircraftType = aircraftType,
    registration = registration,
    divertedTo = divertedTo,
    inbound = inbound?.toEmbedded(),
)

fun FlightEntity.toModel() = Flight(
    id = id,
    tripId = tripId,
    ident = flightNumber?.let { n -> if (airlineIata != null || airlineIcao != null) FlightIdent(airlineIata, airlineIcao, n) else null },
    operatingIdent = operatingIdent,
    codeshares = codeshares.split(',').filter { it.isNotBlank() },
    localDepartureDate = localDepartureDate,
    origin = origin.toModel(),
    destination = destination.toModel(),
    live = live.toModel(),
    providerRefs = ProviderRefs(providerId, providerFlightId),
    baseline = TrackingBaseline(baselineDeparture, baselineArrival, baselineInboundDelayMinutes),
    lastPolledAt = lastPolledAt,
    catchUpPolledAt = catchUpPolledAt,
    isManualEntry = isManualEntry,
    isHistorical = isHistorical,
    manualTakeoffAt = manualTakeoffAt,
    createdAt = createdAt,
)

fun Flight.toEntity() = FlightEntity(
    id = id,
    tripId = tripId,
    airlineIata = ident?.airlineIata,
    airlineIcao = ident?.airlineIcao,
    flightNumber = ident?.number,
    operatingIdent = operatingIdent,
    codeshares = codeshares.joinToString(","),
    localDepartureDate = localDepartureDate,
    origin = origin.toEmbedded(),
    destination = destination.toEmbedded(),
    live = live.toEmbedded(),
    providerId = providerRefs.providerId,
    providerFlightId = providerRefs.providerFlightId,
    baselineDeparture = baseline.departure,
    baselineArrival = baseline.arrival,
    baselineInboundDelayMinutes = baseline.inboundProjectedDelayMinutes,
    lastPolledAt = lastPolledAt,
    catchUpPolledAt = catchUpPolledAt,
    isManualEntry = isManualEntry,
    isHistorical = isHistorical,
    manualTakeoffAt = manualTakeoffAt,
    createdAt = createdAt,
)

fun SnapshotEntity.toModel() = FlightSnapshot(
    id = id,
    flightId = flightId,
    polledAt = polledAt,
    providerId = providerId,
    data = live.toModel(),
    flightLabel = flightLabel,
    originZone = originZone,
    destinationZone = destinationZone,
)

fun FlightSnapshot.toEntity() = SnapshotEntity(
    id = id,
    flightId = flightId,
    polledAt = polledAt,
    providerId = providerId,
    live = data.toEmbedded(),
    flightLabel = flightLabel,
    originZone = originZone,
    destinationZone = destinationZone,
)
