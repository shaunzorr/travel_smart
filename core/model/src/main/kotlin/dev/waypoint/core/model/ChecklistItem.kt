package dev.waypoint.core.model

/** One line of a trip's packing/to-do list. [section] groups lines ("Documents", "Clothes"…). */
data class ChecklistItem(
    val id: Long = 0,
    val tripId: Long,
    val text: String,
    val section: String = "",
    val done: Boolean = false,
    val position: Int = 0,
)
