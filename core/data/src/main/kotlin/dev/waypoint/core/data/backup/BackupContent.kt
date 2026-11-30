package dev.waypoint.core.data.backup

import dev.waypoint.core.common.time.ZoneResolver
import dev.waypoint.core.model.ChecklistItem
import dev.waypoint.core.model.DocumentKind
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.PlanKind
import dev.waypoint.core.model.TravelDocument
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Backup mapping for trip content (format 3): plans, document details, checklist. */
internal fun Plan.toBackup() = BPlan(
    id, tripId, kind.name, title, startDate.toString(), startTime?.toString(), endDate?.toString(), endTime?.toString(), timeZone.id,
    location, endLocation, confirmation, phone, link, notes, createdAt.toEpochMilli(),
)

internal fun BPlan.toModel(tripId: Long): Plan? = runCatching {
    Plan(
        tripId = tripId,
        kind = PlanKind.entries.firstOrNull { it.name == kind } ?: PlanKind.OTHER,
        title = title,
        startDate = LocalDate.parse(startDate), startTime = startTime?.let(LocalTime::parse),
        endDate = endDate?.let(LocalDate::parse), endTime = endTime?.let(LocalTime::parse),
        timeZone = ZoneResolver.resolveOrUtc(timeZone),
        location = location, endLocation = endLocation, confirmation = confirmation, phone = phone, link = link, notes = notes,
        createdAt = Instant.ofEpochMilli(createdAt),
    )
}.getOrNull()

internal fun TravelDocument.toBackup() = BDocument(
    tripId, flightId, stayId, planId, kind.name, title, reference, phone, expiresOn?.toString(), notes, file?.displayName, createdAt.toEpochMilli(),
)

/** The file isn't in the backup: keep the details and say where the original was. */
internal fun BDocument.toModel(tripId: Long?, flightId: Long?, stayId: Long?, planId: Long?): TravelDocument? = runCatching {
    TravelDocument(
        tripId = tripId, flightId = flightId, stayId = stayId, planId = planId,
        kind = DocumentKind.entries.firstOrNull { it.name == kind } ?: DocumentKind.OTHER,
        title = title, reference = reference, phone = phone, expiresOn = expiresOn?.let(LocalDate::parse),
        notes = listOfNotNull(notes, fileName?.let { "File “$it” wasn't in the backup; attach it again." }).joinToString("\n").ifEmpty { null },
        file = null,
        createdAt = Instant.ofEpochMilli(createdAt),
    )
}.getOrNull()

internal fun ChecklistItem.toBackup() = BChecklistItem(tripId, text, section, done, position)
internal fun BChecklistItem.toModel(tripId: Long) = ChecklistItem(tripId = tripId, text = text, section = section, done = done, position = position)
