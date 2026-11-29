package dev.waypoint.core.model

import java.time.Instant
import java.time.LocalDate

data class Flight(
    val id: Long = 0,
    val tripId: Long? = null,
    /** Null only for history entries logged without a flight number. */
    val ident: FlightIdent?,
    /** Operating carrier designator when [ident] is a codeshare, e.g. "MH123". */
    val operatingIdent: String? = null,
    val codeshares: List<String> = emptyList(),
    /** Departure date in the origin airport's local time, as the user knows it. */
    val localDepartureDate: LocalDate,
    val origin: AirportPoint,
    val destination: AirportPoint,
    val live: FlightLiveData,
    val providerRefs: ProviderRefs = ProviderRefs(),
    val baseline: TrackingBaseline = TrackingBaseline(),
    val lastPolledAt: Instant? = null,
    /** First successful poll after landing (post-landing catch-up done). */
    val catchUpPolledAt: Instant? = null,
    val isManualEntry: Boolean = false,
    /** Logged after the fact for stats; never polled. */
    val isHistorical: Boolean = false,
    /** User tapped "I've taken off" or GPS detected it; used when provider data lags. */
    val manualTakeoffAt: Instant? = null,
    val createdAt: Instant,
) {
    /** "QF71", or "PER–MNL" when no flight number was recorded. */
    val label: String get() = ident?.display ?: "${origin.code}–${destination.code}"

    val isCompleted: Boolean get() = isHistorical || live.status.isTerminal || (live.hasLanded && catchUpPolledAt != null)
}

data class ProviderRefs(
    val providerId: String? = null,
    val providerFlightId: String? = null,
)
