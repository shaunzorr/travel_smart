package dev.waypoint.core.model

import java.time.LocalDate
import java.time.ZoneId

/** Passport expiry is a date only; the passport number is never stored. */
data class Profile(
    val homeAirportCode: String? = null,
    val homeTimeZone: ZoneId? = null,
    val passportExpiry: LocalDate? = null,
)
