package dev.waypoint.data.ai

import java.time.LocalDate

/** Something the user shared: the text of an email, a PDF, a screenshot or photo. */
sealed interface ImportPart {
    data class Text(val text: String) : ImportPart
    data class File(val bytes: ByteArray, val mimeType: String, val name: String) : ImportPart
}

sealed interface ExtractResult {
    data class Ok(val itinerary: ExtractedItinerary, val inputTokens: Long, val outputTokens: Long) : ExtractResult
    /** Claude declined to read it (safety classifier). */
    data class Refused(val message: String) : ExtractResult
    data class Failed(val reason: Reason, val message: String) : ExtractResult

    enum class Reason { BAD_KEY, NO_CREDIT, RATE_LIMITED, OVERLOADED, TOO_LARGE, OFFLINE, UNREADABLE, OTHER }
}

/** Reads bookings out of shared confirmations. The key is the user's own, passed per call. */
interface BookingExtractor {
    suspend fun extract(apiKey: String, parts: List<ImportPart>, today: LocalDate): ExtractResult
}
