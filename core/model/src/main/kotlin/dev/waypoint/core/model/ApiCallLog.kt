package dev.waypoint.core.model

import java.time.Instant

data class ApiCallLog(
    val id: Long = 0,
    val timestamp: Instant,
    val provider: String,
    val endpoint: String,
    val resultSets: Int,
    val estimatedCostUsd: Double,
    val httpStatus: Int?,
    val success: Boolean,
)
