package dev.waypoint.core.domain.stats

import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.SeatType
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

/** Inclusive date range on origin-local departure dates. null bounds are open. */
data class DateRange(val start: LocalDate?, val end: LocalDate?) {
    operator fun contains(d: LocalDate): Boolean = (start == null || !d.isBefore(start)) && (end == null || !d.isAfter(end))

    companion object {
        val ALL = DateRange(null, null)
        fun year(y: Int) = DateRange(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))
    }
}

data class Ranked<T>(val key: T, val count: Int)

/** One completed flight, enriched with what stats need. */
data class StatFlight(
    val flightId: Long,
    val label: String,
    val date: LocalDate,
    val route: String,
    val distanceKm: Double?,
    val duration: Duration?,
    val durationEstimated: Boolean,
    val arrivalDelayMinutes: Long?,
    val airline: String?,
)

data class DelayStats(
    val flightsWithData: Int,
    val totalMinutes: Long,
    val averageMinutes: Double,
    val onTimePercent: Double,
    val worst: StatFlight?,
    val averageByAirline: List<Pair<String, Double>>,
)

data class SeatStats(
    val byType: Map<SeatType, Int>,
    val byCabin: Map<CabinClass, Int>,
    val favouriteRow: Int?,
)

data class FlightStats(
    val flights: Int,
    val distanceKm: Double,
    val airborne: Duration,
    val estimatedDurations: Int,
    val timesAroundEarth: Double,
    val percentToMoon: Double,
    val airports: Int,
    val countries: Int,
    val airlines: Int,
    val aircraftTypes: Int,
    val uniqueRegistrations: Int,
    val repeatRegistrations: List<Ranked<String>>,
    val topRoutes: List<Ranked<String>>,
    val topAirports: List<Ranked<String>>,
    val topAirlines: List<Ranked<String>>,
    val topAircraft: List<Ranked<String>>,
    val longestByDistance: StatFlight?,
    val shortestByDistance: StatFlight?,
    val longestByDuration: StatFlight?,
    val shortestByDuration: StatFlight?,
    val delays: DelayStats,
    val seats: SeatStats,
    val timeZonesCrossed: Long,
    val nightFlights: Int,
    val redEyes: Int,
    val busiestMonth: Ranked<YearMonth>?,
    val flightsPerYear: Map<Int, Int>,
    val visitedAirportCodes: Set<String>,
    val routePairs: Set<Pair<String, String>>,
) {
    companion object {
        const val EARTH_CIRCUMFERENCE_KM = 40_075.0
        const val EARTH_MOON_KM = 384_400.0
    }
}
