package dev.waypoint.core.data.importer

import android.net.Uri
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ManualFlightInput
import dev.waypoint.core.data.repository.PastFlightInput
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripContentRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.StoredFile
import dev.waypoint.data.ai.BookingExtractor
import dev.waypoint.data.ai.ExtractResult
import dev.waypoint.data.ai.ImagePrep
import dev.waypoint.data.ai.ImportPart
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

sealed interface ReadResult {
    data class Ready(val draft: ImportDraft) : ReadResult
    data class Failed(val message: String, val needsKey: Boolean = false) : ReadResult
}

/**
 * Share to Waypoint: copy what was shared into private storage, have Claude read it, map the
 * answer to checked drafts, and (after the user reviews) save it into a trip.
 */
@Singleton
class ImportRepository @Inject constructor(
    private val extractor: BookingExtractor,
    private val settings: SettingsRepository,
    private val reference: ReferenceRepository,
    private val flights: FlightRepository,
    private val trips: TripRepository,
    private val content: TripContentRepository,
    private val clock: AppClock,
) {
    /** Copies shared files in and asks Claude. Files are kept so the confirmation can be attached. */
    suspend fun read(uris: List<Uri>, text: String?): ReadResult {
        val key = settings.claudeKey() ?: return ReadResult.Failed("Add your Claude API key in Settings to import bookings.", needsKey = true)
        val stored = mutableListOf<StoredFile>()
        for (uri in uris.take(MAX_FILES)) {
            content.importFile(uri).onSuccess { stored += it }.onFailure { return ReadResult.Failed(it.message ?: "Couldn't read a shared file") }
        }
        val parts = buildList {
            text?.trim()?.takeIf { it.isNotEmpty() }?.let { add(ImportPart.Text(it.take(MAX_TEXT))) }
            stored.filter { it.isPdf || it.isImage || it.mimeType.startsWith("text/") }.forEach { f ->
                val bytes = content.fileFor(f).readBytes()
                add(if (f.isImage) ImagePrep.forClaude(bytes, f.mimeType, f.displayName) else ImportPart.File(bytes, f.mimeType, f.displayName))
            }
        }
        if (parts.isEmpty()) return ReadResult.Failed("Nothing readable was shared. Share an email, a PDF or a screenshot.")
        if (parts.sumOf { (it as? ImportPart.File)?.bytes?.size ?: 0 } > MAX_BYTES) return ReadResult.Failed("That's too much to send at once (over 20 MB). Share fewer pages.")

        val today = LocalDate.now(clock.zone())
        return when (val r = extractor.extract(key, parts, today)) {
            is ExtractResult.Refused -> ReadResult.Failed(r.message)
            is ExtractResult.Failed -> ReadResult.Failed(r.message, needsKey = r.reason == ExtractResult.Reason.BAD_KEY)
            is ExtractResult.Ok -> {
                val codes = r.itinerary.flights.flatMap { listOf(it.from, it.to) }.map { it.trim().uppercase() }.toSet()
                val airports: Map<String, Airport> = codes.mapNotNull { c -> reference.airport(c)?.let { c to it } }.toMap()
                val draft = ImportMapper.map(r.itinerary, airports::get, clock.now(), clock.zone())
                if (draft.isEmpty) return ReadResult.Failed(r.itinerary.notes ?: "No bookings found in what was shared.")
                ReadResult.Ready(draft.copy(files = stored, suggestedTripId = suggestTrip(draft), costUsd = cost(r.inputTokens, r.outputTokens)))
            }
        }
    }

    /** The trip whose dates overlap these bookings, if exactly one does. */
    private suspend fun suggestTrip(d: ImportDraft): Long? {
        val start = d.start ?: return null
        val end = d.end ?: start
        return trips.observeTrips().first().filter { t ->
            val s = t.startDate; val e = t.endDate
            s != null && e != null && !s.isAfter(end.plusDays(1)) && !e.isBefore(start.minusDays(1))
        }.singleOrNull()?.trip?.id
    }

    /** Saves the chosen items. Flights go through the normal add path: same duplicate merging, same tracking. */
    suspend fun apply(draft: ImportDraft, sel: ImportSelection): ImportOutcome {
        val tripId = when (val t = sel.target) {
            is ImportTarget.ExistingTrip -> t.id
            is ImportTarget.NewTrip -> trips.create(t.name, emptyList())
        }
        var added = 0; var merged = 0
        val problems = mutableListOf<String>()
        val flightIds = mutableListOf<Long>()
        draft.flights.forEachIndexed { i, f ->
            if (i !in sel.flights) return@forEachIndexed
            val result = addFlight(f)
            if (result == null) { problems += "${f.label}: no times in the confirmation and no FlightAware key to look them up"; return@forEachIndexed }
            if (result.existed) merged++ else added++
            flightIds += result.flightId
            // Never pull an already-saved flight out of another trip without asking.
            val current = flights.get(result.flightId)?.tripId
            if (current == null) trips.assign(result.flightId, tripId)
            else if (current != tripId) problems += "${f.label} was already in another trip; left it there"
        }
        val stayIds = draft.stays.filterIndexed { i, _ -> i in sel.stays }.map { trips.saveStay(it.copy(tripId = tripId)) }.also { added += it.size }
        val planIds = draft.plans.filterIndexed { i, _ -> i in sel.plans }.map { content.savePlan(it.copy(tripId = tripId)) }.also { added += it.size }

        if (sel.keepDocument) {
            val base = draft.document ?: dev.waypoint.core.model.TravelDocument(title = draft.tripName + " booking", createdAt = clock.now())
            // A confirmation for exactly one thing lives with that thing; anything wider, with the trip.
            val owner = when {
                stayIds.size == 1 && flightIds.isEmpty() && planIds.isEmpty() -> base.copy(tripId = tripId, stayId = stayIds.single())
                planIds.size == 1 && flightIds.isEmpty() && stayIds.isEmpty() -> base.copy(tripId = tripId, planId = planIds.single())
                else -> base.copy(tripId = tripId)
            }
            if (draft.files.isEmpty()) content.saveDocument(owner)
            else draft.files.forEachIndexed { i, f -> content.saveDocument(owner.copy(file = f, title = if (draft.files.size > 1) "${owner.title} (${i + 1})" else owner.title)) }
        }
        return ImportOutcome(tripId, added, merged, problems)
    }

    /** FlightAware lookup when there's a key and the date is in range; else the confirmation's own times. */
    private suspend fun addFlight(f: DraftFlight): dev.waypoint.core.data.repository.AddResult? {
        val now = clock.now()
        if (f.ident != null && settings.current().hasApiKey && flights.canLookUpLive(f.date)) {
            val found = flights.search(f.ident.display, f.date)
            if (found is Outcome.Success) {
                found.value.firstOrNull { it.origin.code == f.origin.code && it.destination.code == f.destination.code }
                    ?.let { return flights.addFromCandidate(it, f.date, f.booking) }
            }
        }
        val flown = f.arrival?.isBefore(now) ?: f.date.isBefore(LocalDate.now(clock.zone()))
        return when {
            flown -> flights.addPast(PastFlightInput(f.ident, f.date, f.origin, f.destination, f.departure, f.arrival), f.booking)
            f.ident != null && f.departure != null && f.arrival != null ->
                flights.addManual(ManualFlightInput(f.ident, f.date, f.origin, f.destination, f.departure, f.arrival), f.booking)
            else -> null
        }
    }

    /** Claude Opus 5.5 list price: $4 / $20 per million input / output tokens. */
    private fun cost(input: Long, output: Long) = input * 4.0 / 1_000_000 + output * 20.0 / 1_000_000

    private companion object {
        const val MAX_FILES = 5
        const val MAX_TEXT = 100_000
        const val MAX_BYTES = 20_000_000
    }
}
