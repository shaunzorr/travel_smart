package dev.waypoint.core.data.importer

import android.net.Uri
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.ManualFlightInput
import dev.waypoint.core.data.repository.PastFlightInput
import dev.waypoint.core.data.repository.ReferenceRepository
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.model.Airport
import dev.waypoint.data.ai.BookingExtractor
import dev.waypoint.data.ai.ExtractResult
import dev.waypoint.data.ai.ImagePrep
import dev.waypoint.data.ai.ImportPart
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface ReadResult {
    data class Ready(val draft: ImportDraft) : ReadResult
    data class Failed(val message: String, val needsKey: Boolean = false) : ReadResult
}

/**
 * Share to Waypoint: have Claude read what was shared, map the answer to checked drafts, and
 * (after the user reviews) save the flights and stays into a trip. Shared files are read into
 * memory for the request only; nothing is kept.
 */
@Singleton
class ImportRepository @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val extractor: BookingExtractor,
    private val settings: SettingsRepository,
    private val reference: ReferenceRepository,
    private val flights: FlightRepository,
    private val trips: TripRepository,
    private val clock: AppClock,
) {
    /** Reads what was shared and asks Claude. */
    suspend fun read(uris: List<Uri>, text: String?): ReadResult {
        val key = settings.claudeKey() ?: return ReadResult.Failed("Add your Claude API key in Settings to import bookings.", needsKey = true)
        val files = try {
            withContext(Dispatchers.IO) { uris.take(MAX_FILES).mapNotNull(::readShared) }
        } catch (e: java.io.IOException) {
            return ReadResult.Failed("Couldn't read a shared file")
        } catch (e: SecurityException) {
            return ReadResult.Failed("Waypoint wasn't given access to that file. Share it again.")
        }
        val parts = buildList {
            text?.trim()?.takeIf { it.isNotEmpty() }?.let { add(ImportPart.Text(it.take(MAX_TEXT))) }
            files.forEach { f -> add(if (f.mimeType.startsWith("image/")) ImagePrep.forClaude(f.bytes, f.mimeType, f.name) else f) }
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
                ReadResult.Ready(draft.copy(suggestedTripId = suggestTrip(draft), costUsd = cost(r.inputTokens, r.outputTokens)))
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
        draft.flights.forEachIndexed { i, f ->
            if (i !in sel.flights) return@forEachIndexed
            val result = addFlight(f)
            if (result == null) { problems += "${f.label}: no times in the confirmation and no FlightAware key to look them up"; return@forEachIndexed }
            if (result.existed) merged++ else added++
            // Never pull an already-saved flight out of another trip without asking.
            val current = flights.get(result.flightId)?.tripId
            if (current == null) trips.assign(result.flightId, tripId)
            else if (current != tripId) problems += "${f.label} was already in another trip; left it there"
        }
        draft.stays.filterIndexed { i, _ -> i in sel.stays }.forEach { trips.saveStay(it.copy(tripId = tripId)); added++ }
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

    /** One shared PDF, image or text file, read into memory (Claude's request limit applies). */
    private fun readShared(uri: Uri): ImportPart.File? {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: return null
        if (mime != "application/pdf" && !mime.startsWith("image/") && !mime.startsWith("text/")) return null
        var name = "shared"
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { name = it } }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return ImportPart.File(bytes, mime, name)
    }

    private companion object {
        const val MAX_FILES = 5
        const val MAX_TEXT = 100_000
        const val MAX_BYTES = 20_000_000
    }
}
