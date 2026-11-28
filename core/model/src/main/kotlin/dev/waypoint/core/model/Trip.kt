package dev.waypoint.core.model

import java.time.LocalDate

/**
 * Groups travel items. Today only flights; hotels will join via their own table
 * referencing [id], so the date range stays derived rather than stored.
 */
data class Trip(
    val id: Long = 0,
    val name: String,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
)
