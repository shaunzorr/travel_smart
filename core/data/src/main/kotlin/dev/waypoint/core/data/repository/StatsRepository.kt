package dev.waypoint.core.data.repository

import dev.waypoint.core.domain.stats.DateRange
import dev.waypoint.core.domain.stats.FlightStats
import dev.waypoint.core.domain.stats.StatsCalculator
import dev.waypoint.core.model.Airport
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Joins flights with bundled airport data and runs the pure stats engine. Fully offline. */
@Singleton
class StatsRepository @Inject constructor(
    private val flights: FlightRepository,
    private val reference: ReferenceRepository,
) {
    private val airportCache = HashMap<String, Airport?>()

    fun observe(range: Flow<DateRange>): Flow<FlightStats> =
        combine(flights.observeFlights(), range) { all, r -> all to r }.map { (all, r) ->
            val codes = all.flatMap { listOf(it.flight.origin.code, it.flight.destination.code) }.toSet()
            for (c in codes) if (c !in airportCache) airportCache[c] = reference.airport(c)
            StatsCalculator.compute(all, { airportCache[it] }, r)
        }

    /** Airports with coordinates for every code in [codes] (route map). */
    suspend fun airports(codes: Set<String>): List<Airport> = codes.mapNotNull { c ->
        if (c !in airportCache) airportCache[c] = reference.airport(c)
        airportCache[c]
    }

}
