package dev.waypoint.data.providers.aeroapi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Raw AeroAPI v4 shapes. Internal to this package: nothing outside the provider sees them. */
@Serializable
internal data class AeroFlightsResponse(
    val flights: List<AeroFlight> = emptyList(),
    @SerialName("num_pages") val numPages: Int = 1,
)

@Serializable
internal data class AeroFlight(
    val ident: String,
    @SerialName("ident_icao") val identIcao: String? = null,
    @SerialName("ident_iata") val identIata: String? = null,
    @SerialName("fa_flight_id") val faFlightId: String,
    @SerialName("operator") val operator: String? = null,
    @SerialName("operator_icao") val operatorIcao: String? = null,
    @SerialName("operator_iata") val operatorIata: String? = null,
    @SerialName("flight_number") val flightNumber: String? = null,
    val registration: String? = null,
    @SerialName("inbound_fa_flight_id") val inboundFaFlightId: String? = null,
    val codeshares: List<String> = emptyList(),
    @SerialName("codeshares_iata") val codesharesIata: List<String> = emptyList(),
    val blocked: Boolean = false,
    val diverted: Boolean = false,
    val cancelled: Boolean = false,
    val origin: AeroAirport? = null,
    val destination: AeroAirport? = null,
    @SerialName("departure_delay") val departureDelaySeconds: Long? = null,
    @SerialName("arrival_delay") val arrivalDelaySeconds: Long? = null,
    @SerialName("scheduled_out") val scheduledOut: String? = null,
    @SerialName("estimated_out") val estimatedOut: String? = null,
    @SerialName("actual_out") val actualOut: String? = null,
    @SerialName("scheduled_off") val scheduledOff: String? = null,
    @SerialName("estimated_off") val estimatedOff: String? = null,
    @SerialName("actual_off") val actualOff: String? = null,
    @SerialName("scheduled_on") val scheduledOn: String? = null,
    @SerialName("estimated_on") val estimatedOn: String? = null,
    @SerialName("actual_on") val actualOn: String? = null,
    @SerialName("scheduled_in") val scheduledIn: String? = null,
    @SerialName("estimated_in") val estimatedIn: String? = null,
    @SerialName("actual_in") val actualIn: String? = null,
    @SerialName("progress_percent") val progressPercent: Int? = null,
    val status: String? = null,
    @SerialName("aircraft_type") val aircraftType: String? = null,
    @SerialName("gate_origin") val gateOrigin: String? = null,
    @SerialName("gate_destination") val gateDestination: String? = null,
    @SerialName("terminal_origin") val terminalOrigin: String? = null,
    @SerialName("terminal_destination") val terminalDestination: String? = null,
    @SerialName("baggage_claim") val baggageClaim: String? = null,
)

@Serializable
internal data class AeroAirport(
    val code: String? = null,
    @SerialName("code_icao") val codeIcao: String? = null,
    @SerialName("code_iata") val codeIata: String? = null,
    val timezone: String? = null,
    val name: String? = null,
    val city: String? = null,
)

@Serializable
internal data class AeroSchedulesResponse(
    val scheduled: List<AeroScheduled> = emptyList(),
    @SerialName("num_pages") val numPages: Int = 1,
)

@Serializable
internal data class AeroScheduled(
    val ident: String,
    @SerialName("ident_icao") val identIcao: String? = null,
    @SerialName("ident_iata") val identIata: String? = null,
    @SerialName("actual_ident") val actualIdent: String? = null,
    @SerialName("actual_ident_icao") val actualIdentIcao: String? = null,
    @SerialName("actual_ident_iata") val actualIdentIata: String? = null,
    @SerialName("aircraft_type") val aircraftType: String? = null,
    @SerialName("scheduled_in") val scheduledIn: String,
    @SerialName("scheduled_out") val scheduledOut: String,
    val origin: String? = null,
    @SerialName("origin_icao") val originIcao: String? = null,
    @SerialName("origin_iata") val originIata: String? = null,
    val destination: String? = null,
    @SerialName("destination_icao") val destinationIcao: String? = null,
    @SerialName("destination_iata") val destinationIata: String? = null,
    @SerialName("fa_flight_id") val faFlightId: String? = null,
)

@Serializable
internal data class AeroError(
    val title: String? = null,
    val reason: String? = null,
    val detail: String? = null,
    val status: Int? = null,
)
