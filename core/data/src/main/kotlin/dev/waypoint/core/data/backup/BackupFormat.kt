package dev.waypoint.core.data.backup

import kotlinx.serialization.Serializable

/**
 * Plain-data backup document (encrypted on disk by [BackupCodec]). Versioned independently of
 * the Room schema so restores survive future migrations. Deliberately excluded: API keys
 * (Keystore-bound, can't move devices anyway), API call logs and raw poll snapshots.
 */
@Serializable
data class BackupDocument(
    val formatVersion: Int = CURRENT_VERSION,
    val createdAtEpochMs: Long,
    val app: String = "waypoint",
    val trips: List<BTrip> = emptyList(),
    val flights: List<BFlight> = emptyList(),
    val profile: BProfile? = null,
    /** Added in format 2; absent (empty) in older files. */
    val stays: List<BStay> = emptyList(),
    // Format 3 also carried plans, documents and checklists (features since removed); readers ignore them.
) {
    companion object { const val CURRENT_VERSION = 3 }
}


@Serializable
data class BStay(
    val tripId: Long,
    val id: Long = 0, val kind: String, val name: String, val address: String?,
    val checkIn: String, val checkOut: String, val checkInTime: String?, val checkOutTime: String?, val timeZone: String,
    val confirmation: String?, val phone: String?, val link: String?, val notes: String?, val createdAt: Long,
)

@Serializable data class BTrip(val id: Long, val name: String)

@Serializable data class BProfile(val homeAirportCode: String?, val homeTimeZone: String?, val passportExpiry: String?)

@Serializable
data class BFlight(
    val tripId: Long?,
    val id: Long = 0,
    val airlineIata: String?, val airlineIcao: String?, val flightNumber: String?,
    val operatingIdent: String?, val codeshares: List<String>,
    val localDepartureDate: String,
    val origin: BAirport, val destination: BAirport,
    val status: String,
    val depScheduled: Long?, val depEstimated: Long?, val depActual: Long?,
    val arrScheduled: Long?, val arrEstimated: Long?, val arrActual: Long?,
    val actualTakeoff: Long?, val actualLanding: Long?,
    val depTerminal: String?, val depGate: String?, val arrTerminal: String?, val arrGate: String?,
    val baggageBelt: String?, val aircraftType: String?, val registration: String?, val divertedTo: String?,
    val providerId: String?, val providerFlightId: String?,
    val lastPolledAt: Long?, val catchUpPolledAt: Long?,
    val isManualEntry: Boolean, val isHistorical: Boolean, val createdAt: Long,
    val booking: BBooking? = null,
    val events: List<BEvent> = emptyList(),
)

@Serializable data class BAirport(val iata: String?, val icao: String?, val name: String?, val city: String?, val timeZone: String)

@Serializable
data class BBooking(
    val bookingReference: String?, val seat: String?, val cabinClass: String, val seatType: String, val seatTypeSource: String,
    val checkInOpensAt: Long?, val notes: String?,
    val notifyChanges: Boolean, val notifyInbound: Boolean, val notifyLive: Boolean,
    val leaveBufferMinutes: Int?, val driveMinutes: Int?,
)

@Serializable data class BEvent(val type: String, val occurredAt: Long, val oldValue: String?, val newValue: String?, val message: String)
