package dev.waypoint.core.database.mapper

import dev.waypoint.core.database.reference.AircraftTypeEntity
import dev.waypoint.core.database.reference.AirportEntity
import dev.waypoint.core.database.user.entity.ApiCallLogEntity
import dev.waypoint.core.database.user.entity.BookingEntity
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.database.user.entity.ProfileEntity
import dev.waypoint.core.database.user.entity.TripEntity
import dev.waypoint.core.model.AircraftType
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.ApiCallLog
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.FlightEvent
import dev.waypoint.core.model.FlightNotificationPrefs
import dev.waypoint.core.model.Profile
import dev.waypoint.core.model.Trip
import dev.waypoint.core.common.time.ZoneResolver

fun BookingEntity.toModel() = Booking(
    flightId = flightId,
    bookingReference = bookingReference,
    seat = seat,
    cabinClass = cabinClass,
    seatType = seatType,
    seatTypeSource = seatTypeSource,
    checkInOpensAt = checkInOpensAt,
    notes = notes,
    notifications = FlightNotificationPrefs(notifyChanges, notifyInbound, notifyLive),
    leaveBufferMinutes = leaveBufferMinutes,
    driveMinutes = driveMinutes,
)

fun Booking.toEntity() = BookingEntity(
    flightId = flightId,
    bookingReference = bookingReference,
    seat = seat,
    cabinClass = cabinClass,
    seatType = seatType,
    seatTypeSource = seatTypeSource,
    checkInOpensAt = checkInOpensAt,
    notes = notes,
    notifyChanges = notifications.changes,
    notifyInbound = notifications.inboundWarnings,
    notifyLive = notifications.liveNotification,
    leaveBufferMinutes = leaveBufferMinutes,
    driveMinutes = driveMinutes,
)

fun EventEntity.toModel() = FlightEvent(id, flightId, type, occurredAt, oldValue, newValue, message, notified)
fun FlightEvent.toEntity() = EventEntity(id, flightId, type, occurredAt, oldValue, newValue, message, notified)

fun TripEntity.toModel() = Trip(id = id, name = name)

fun ApiCallLogEntity.toModel() = ApiCallLog(id, timestamp, provider, endpoint, resultSets, estimatedCostUsd, httpStatus, success)
fun ApiCallLog.toEntity() = ApiCallLogEntity(id, timestamp, provider, endpoint, resultSets, estimatedCostUsd, httpStatus, success)

fun ProfileEntity.toModel() = Profile(homeAirportCode, homeTimeZone, passportExpiry)
fun Profile.toEntity() = ProfileEntity(homeAirportCode = homeAirportCode, homeTimeZone = homeTimeZone, passportExpiry = passportExpiry)

fun AirportEntity.toModel() = Airport(
    iata = iata,
    icao = icao,
    name = name,
    city = city,
    countryCode = countryCode,
    latitude = latitude,
    longitude = longitude,
    timeZone = ZoneResolver.resolveOrUtc(timeZone),
)

fun AircraftTypeEntity.toModel() = AircraftType(icaoCode, name, manufacturer, layout, isWidebody)

fun dev.waypoint.core.database.user.entity.StayEntity.toModel() = dev.waypoint.core.model.Stay(
    id = id, tripId = tripId, kind = kind, name = name, address = address,
    checkIn = checkIn, checkOut = checkOut, checkInTime = checkInTime, checkOutTime = checkOutTime,
    timeZone = timeZone, confirmation = confirmation, phone = phone, link = link, notes = notes, createdAt = createdAt,
)

fun dev.waypoint.core.model.Stay.toEntity() = dev.waypoint.core.database.user.entity.StayEntity(
    id = id, tripId = tripId, kind = kind, name = name, address = address,
    checkIn = checkIn, checkOut = checkOut, checkInTime = checkInTime, checkOutTime = checkOutTime,
    timeZone = timeZone, confirmation = confirmation, phone = phone, link = link, notes = notes, createdAt = createdAt,
)

fun dev.waypoint.core.database.user.entity.PlanEntity.toModel() = dev.waypoint.core.model.Plan(
    id, tripId, kind, title, startDate, startTime, endDate, endTime, timeZone, location, endLocation, confirmation, phone, link, notes, createdAt,
)

fun dev.waypoint.core.model.Plan.toEntity() = dev.waypoint.core.database.user.entity.PlanEntity(
    id, tripId, kind, title, startDate, startTime, endDate, endTime, timeZone, location, endLocation, confirmation, phone, link, notes, createdAt,
)

fun dev.waypoint.core.database.user.entity.DocumentEntity.toModel() = dev.waypoint.core.model.TravelDocument(
    id = id, tripId = tripId, flightId = flightId, stayId = stayId, planId = planId, kind = kind, title = title,
    reference = reference, phone = phone, expiresOn = expiresOn, notes = notes,
    file = fileName?.let { dev.waypoint.core.model.StoredFile(it, fileDisplayName ?: it, fileMime ?: "application/octet-stream", fileSize ?: 0) },
    createdAt = createdAt,
)

fun dev.waypoint.core.model.TravelDocument.toEntity() = dev.waypoint.core.database.user.entity.DocumentEntity(
    id, tripId, flightId, stayId, planId, kind, title, reference, phone, expiresOn, notes,
    file?.name, file?.displayName, file?.mimeType, file?.sizeBytes, createdAt,
)

fun dev.waypoint.core.database.user.entity.ChecklistEntity.toModel() = dev.waypoint.core.model.ChecklistItem(id, tripId, text, section, done, position)

fun dev.waypoint.core.model.ChecklistItem.toEntity() = dev.waypoint.core.database.user.entity.ChecklistEntity(id, tripId, text, section, done, position)
