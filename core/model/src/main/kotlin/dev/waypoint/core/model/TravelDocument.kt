package dev.waypoint.core.model

import java.time.Instant
import java.time.LocalDate

enum class DocumentKind(val label: String) {
    BOOKING("Booking confirmation"),
    BOARDING_PASS("Boarding pass"),
    TICKET("Ticket"),
    RECEIPT("Receipt / invoice"),
    INSURANCE("Travel insurance"),
    VISA("Visa / entry permit"),
    ID("Passport / ID copy"),
    HEALTH("Health / vaccination"),
    ITINERARY("Itinerary"),
    OTHER("Other"),
}

/**
 * Something you need to show or keep: a file (PDF/photo stored privately on the phone), key
 * details (policy number, hotline, expiry), or both. Belongs to a trip and/or one flight, stay or
 * plan, so it shows up where you'll look for it.
 */
data class TravelDocument(
    val id: Long = 0,
    val tripId: Long? = null,
    val flightId: Long? = null,
    val stayId: Long? = null,
    val planId: Long? = null,
    val kind: DocumentKind = DocumentKind.BOOKING,
    val title: String,
    /** Policy / booking / visa number. */
    val reference: String? = null,
    /** e.g. the insurer's 24 h emergency line. */
    val phone: String? = null,
    val expiresOn: LocalDate? = null,
    val notes: String? = null,
    val file: StoredFile? = null,
    val createdAt: Instant,
) {
    /** True when it expires before [date] (e.g. the end of the trip). */
    fun expiresBefore(date: LocalDate): Boolean = expiresOn?.isBefore(date) == true
}

/** A file copied into the app's private storage; [name] is relative to the documents folder. */
data class StoredFile(val name: String, val displayName: String, val mimeType: String, val sizeBytes: Long) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
    val isPdf: Boolean get() = mimeType == "application/pdf"
}
