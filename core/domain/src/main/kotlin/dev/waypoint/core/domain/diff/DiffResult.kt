package dev.waypoint.core.domain.diff

import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.TrackingBaseline

/** An event before it is persisted (no id, no flight id yet bound to storage). */
data class DetectedEvent(
    val type: FlightEventType,
    val oldValue: String?,
    val newValue: String?,
    val message: String,
)

data class DiffResult(
    val events: List<DetectedEvent>,
    /** Baseline to persist after these events are recorded. */
    val baseline: TrackingBaseline,
)
