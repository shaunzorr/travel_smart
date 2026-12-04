package dev.waypoint.data.ai

import kotlinx.serialization.Serializable

/**
 * What Claude read out of a confirmation, exactly as the schema in [ItinerarySchema] defines it.
 * Strings throughout (dates `yyyy-MM-dd`, times `HH:mm`, local to the place; empty = not stated); the app validates
 * and converts them, so a bad value drops one field, not the import.
 */
@Serializable
data class ExtractedItinerary(
    val tripName: String? = null,
    val flights: List<ExtractedFlight> = emptyList(),
    val stays: List<ExtractedStay> = emptyList(),
    val plans: List<ExtractedPlan> = emptyList(),
    val documents: List<ExtractedDocument> = emptyList(),
    /** Anything Claude had to assume or couldn't read, shown to the user before saving. */
    val notes: String? = null,
) {
    /** The shared document's details, if Claude recognised one. */
    val document: ExtractedDocument? get() = documents.firstOrNull()
    val isEmpty: Boolean get() = flights.isEmpty() && stays.isEmpty() && plans.isEmpty() && document == null
}

@Serializable
data class ExtractedFlight(
    val airline: String? = null,
    val flightNumber: String? = null,
    val date: String,
    val from: String,
    val to: String,
    val departureTime: String? = null,
    val arrivalDate: String? = null,
    val arrivalTime: String? = null,
    val bookingReference: String? = null,
    val seat: String? = null,
    val cabin: String? = null,
)

@Serializable
data class ExtractedStay(
    val kind: String,
    val name: String,
    val address: String? = null,
    val city: String? = null,
    val timeZone: String? = null,
    val checkIn: String,
    val checkOut: String,
    val checkInTime: String? = null,
    val checkOutTime: String? = null,
    val confirmation: String? = null,
    val phone: String? = null,
)

@Serializable
data class ExtractedPlan(
    val kind: String,
    val title: String,
    val startDate: String,
    val startTime: String? = null,
    val endDate: String? = null,
    val endTime: String? = null,
    val timeZone: String? = null,
    val location: String? = null,
    val endLocation: String? = null,
    val confirmation: String? = null,
    val phone: String? = null,
)

@Serializable
data class ExtractedDocument(
    val kind: String,
    val title: String,
    val reference: String? = null,
    val phone: String? = null,
    val expiresOn: String? = null,
)
