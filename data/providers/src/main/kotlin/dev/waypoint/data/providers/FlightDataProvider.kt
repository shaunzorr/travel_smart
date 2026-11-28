package dev.waypoint.data.providers

import dev.waypoint.core.common.Outcome
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.InboundFlight
import java.time.Instant
import java.time.LocalDate

/**
 * The only door to flight data. Implementations normalise everything into our models;
 * no other module ever sees provider JSON. Adding Flightradar24 or AeroDataBox means one
 * new implementation of this interface plus a Hilt binding.
 */
interface FlightDataProvider {
    val id: String

    /** Candidate legs for a flight number departing on [localDate] (origin-local date). */
    suspend fun search(ident: FlightIdent, localDate: LocalDate): Outcome<List<ProviderFlight>>

    /**
     * Current status of one tracked flight. [preferSchedule] asks for cheap schedule-only data
     * (used far from departure). Returns null when the provider no longer knows the flight.
     */
    suspend fun status(ref: TrackedFlightRef, preferSchedule: Boolean): Outcome<ProviderFlight?>

    /**
     * Past flights older than the live window, with actual times where the provider has them.
     * Separate from [search] because it costs more; callers must ask the user first.
     */
    suspend fun history(ident: FlightIdent, localDate: LocalDate): Outcome<List<ProviderFlight>>

    /** Estimated cost in USD of one [history] call, shown to the user before they confirm. */
    val historyLookupCostUsd: Double

    /** Whether [search] can still see a flight on [localDate] (otherwise only [history] can). */
    fun isWithinLiveWindow(localDate: LocalDate): Boolean

    /** The aircraft's previous leg, given the provider id reported on my flight. */
    suspend fun inbound(inboundProviderFlightId: String): Outcome<InboundFlight?>
}

data class TrackedFlightRef(
    val ident: FlightIdent,
    val localDate: LocalDate,
    val providerFlightId: String?,
    val originCode: String?,
    val scheduledDeparture: Instant?,
)
