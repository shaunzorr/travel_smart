package dev.waypoint.core.domain.stats

import dev.waypoint.core.common.geo.GeoMath
import dev.waypoint.core.common.time.ZoneMath
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightWithBooking
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.domain.seat.SeatTypeInference
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.abs

/**
 * Lifetime stats, computed locally from completed flights. Pure: give it flights and a way to
 * look up airports (for coordinates and countries).
 *
 * Duration precedence: wheels-off → wheels-on (true airborne time), then gate-to-gate actuals,
 * then schedule, then an estimate from distance (cruise 800 km/h + 30 min taxi/climb).
 * On-time uses arrival delay ≤ 15 min, the industry (DOT/OAG) definition.
 */
object StatsCalculator {
    const val ON_TIME_MINUTES = 15L
    private const val CRUISE_KMH = 800.0
    private val OVERHEAD: Duration = Duration.ofMinutes(30)
    private const val TOP_N = 5

    fun isCountable(f: Flight, now: Instant): Boolean {
        if (f.live.isCancelled) return false
        if (f.isHistorical || f.live.hasLanded) return true
        val arrival = f.live.arrival.best ?: return false
        return arrival.isBefore(now)
    }

    fun compute(
        items: List<FlightWithBooking>,
        airports: (String) -> Airport?,
        range: DateRange = DateRange.ALL,
        now: Instant = Instant.now(),
    ): FlightStats {
        val flights = items.filter { isCountable(it.flight, now) && it.flight.localDepartureDate in range }
        val stat = flights.map { toStat(it.flight, airports) }

        val airportCodes = flights.flatMap { listOf(it.flight.origin.code, it.flight.destination.code) }
        val countries = airportCodes.mapNotNull { airports(it)?.countryCode }.toSet()
        val airlines = flights.mapNotNull { airlineOf(it.flight) }
        val types = flights.mapNotNull { it.flight.live.aircraftType }
        val regs = flights.mapNotNull { it.flight.live.registration }
        val routes = flights.map { routeKey(it.flight) }

        val withDistance = stat.filter { it.distanceKm != null }
        val withDuration = stat.filter { it.duration != null }
        val totalKm = withDistance.sumOf { it.distanceKm!! }

        return FlightStats(
            flights = flights.size,
            distanceKm = totalKm,
            airborne = withDuration.fold(Duration.ZERO) { acc, s -> acc.plus(s.duration) },
            estimatedDurations = stat.count { it.durationEstimated },
            timesAroundEarth = totalKm / FlightStats.EARTH_CIRCUMFERENCE_KM,
            percentToMoon = totalKm / FlightStats.EARTH_MOON_KM * 100,
            airports = airportCodes.toSet().size,
            countries = countries.size,
            airlines = airlines.toSet().size,
            aircraftTypes = types.toSet().size,
            uniqueRegistrations = regs.toSet().size,
            repeatRegistrations = ranked(regs).filter { it.count > 1 },
            topRoutes = ranked(routes).take(TOP_N),
            topAirports = ranked(airportCodes).take(TOP_N),
            topAirlines = ranked(airlines).take(TOP_N),
            topAircraft = ranked(types).take(TOP_N),
            longestByDistance = withDistance.maxByOrNull { it.distanceKm!! },
            shortestByDistance = withDistance.minByOrNull { it.distanceKm!! },
            longestByDuration = withDuration.maxByOrNull { it.duration!! },
            shortestByDuration = withDuration.minByOrNull { it.duration!! },
            delays = delays(stat),
            seats = seats(flights),
            timeZonesCrossed = flights.sumOf { zonesCrossed(it.flight) },
            nightFlights = flights.count { isNight(it.flight) },
            redEyes = flights.count { isRedEye(it.flight, durationOf(it.flight, airports).first) },
            busiestMonth = ranked(flights.map { YearMonth.from(it.flight.localDepartureDate) }).firstOrNull(),
            flightsPerYear = flights.groupingBy { it.flight.localDepartureDate.year }.eachCount().toSortedMap(),
            visitedAirportCodes = airportCodes.toSet(),
            routePairs = flights.map { pair(it.flight) }.toSet(),
        )
    }

    internal fun toStat(f: Flight, airports: (String) -> Airport?): StatFlight {
        val km = distanceKm(f, airports)
        val (duration, estimated) = durationOf(f, airports)
        val arr = f.live.arrival
        val delay = if (arr.actual != null && arr.scheduled != null) Duration.between(arr.scheduled, arr.actual).toMinutes().coerceAtLeast(0) else null
        return StatFlight(f.id, f.label, f.localDepartureDate, "${f.origin.code}→${f.destination.code}", km, duration, estimated, delay, airlineOf(f))
    }

    fun distanceKm(f: Flight, airports: (String) -> Airport?): Double? {
        val a = airports(f.origin.code) ?: return null
        val b = airports(f.destination.code) ?: return null
        return GeoMath.greatCircleKm(a.latitude, a.longitude, b.latitude, b.longitude)
    }

    /** @return duration and whether it was estimated from distance. */
    fun durationOf(f: Flight, airports: (String) -> Airport?): Pair<Duration?, Boolean> {
        val l = f.live
        val candidates = listOf(
            l.actualTakeoff to l.actualLanding,
            l.departure.actual to l.arrival.actual,
            l.departure.scheduled to l.arrival.scheduled,
        )
        for ((from, to) in candidates) {
            if (from != null && to != null && to.isAfter(from)) return Duration.between(from, to) to false
        }
        val km = distanceKm(f, airports) ?: return null to false
        return Duration.ofMinutes((km / CRUISE_KMH * 60).toLong()).plus(OVERHEAD) to true
    }

    /** Operating carrier when known (that's who you actually flew), else marketing carrier. */
    fun airlineOf(f: Flight): String? {
        val op = f.operatingIdent?.let { dev.waypoint.core.domain.ident.FlightIdentParser.parse(it) }
        val id = op ?: f.ident ?: return null
        return id.airlineIata ?: id.airlineIcao
    }

    private fun pair(f: Flight): Pair<String, String> {
        val (a, b) = listOf(f.origin.code, f.destination.code).sorted()
        return a to b
    }

    private fun routeKey(f: Flight): String = pair(f).let { "${it.first}–${it.second}" }

    private fun <T> ranked(items: List<T>): List<Ranked<T>> =
        items.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<T, Int>> { it.value }.thenBy { it.key.toString() })
            .map { Ranked(it.key, it.value) }

    private fun delays(stat: List<StatFlight>): DelayStats {
        val withData = stat.filter { it.arrivalDelayMinutes != null }
        val total = withData.sumOf { it.arrivalDelayMinutes!! }
        val onTime = withData.count { it.arrivalDelayMinutes!! <= ON_TIME_MINUTES }
        val byAirline = withData.filter { it.airline != null }.groupBy { it.airline!! }
            .mapValues { (_, l) -> l.map { it.arrivalDelayMinutes!! }.average() }
            .entries.sortedByDescending { it.value }.map { it.key to it.value }
        return DelayStats(
            flightsWithData = withData.size,
            totalMinutes = total,
            averageMinutes = if (withData.isEmpty()) 0.0 else total.toDouble() / withData.size,
            onTimePercent = if (withData.isEmpty()) 0.0 else onTime * 100.0 / withData.size,
            worst = withData.filter { it.arrivalDelayMinutes!! > 0 }.maxByOrNull { it.arrivalDelayMinutes!! },
            averageByAirline = byAirline,
        )
    }

    private fun seats(items: List<FlightWithBooking>): SeatStats {
        val bookings = items.mapNotNull { it.booking }
        val rows = bookings.mapNotNull { b -> b.seat?.let { SeatTypeInference.parse(it)?.row } }
        return SeatStats(
            byType = bookings.map { it.seatType }.filter { it != SeatType.UNKNOWN }.groupingBy { it }.eachCount(),
            byCabin = bookings.map { it.cabinClass }.filter { it != CabinClass.UNKNOWN }.groupingBy { it }.eachCount(),
            favouriteRow = ranked(rows).firstOrNull()?.key,
        )
    }

    /** Absolute UTC-offset change in whole hours (rounded), DST-aware at departure time. */
    fun zonesCrossed(f: Flight): Long {
        val at = f.live.departure.best ?: f.localDepartureDate.atStartOfDay(f.origin.timeZone).toInstant()
        val diff = ZoneMath.offsetDifference(f.origin.timeZone, f.destination.timeZone, at)
        return Math.round(abs(diff.toMinutes()) / 60.0)
    }

    /** Departs 22:00–04:59 origin-local time. */
    fun isNight(f: Flight): Boolean {
        val dep = f.live.departure.best ?: return false
        val t = dep.atZone(f.origin.timeZone).toLocalTime()
        return !t.isBefore(LocalTime.of(22, 0)) || t.isBefore(LocalTime.of(5, 0))
    }

    /** Departs 21:00–02:59, ≥ 4 h in the air, lands 04:00–10:59 local the next morning. */
    fun isRedEye(f: Flight, duration: Duration?): Boolean {
        val dep = f.live.departure.best ?: return false
        val arr = f.live.arrival.best ?: return false
        if (duration == null || duration < Duration.ofHours(4)) return false
        val d = dep.atZone(f.origin.timeZone).toLocalTime()
        val a = arr.atZone(f.destination.timeZone).toLocalTime()
        val departsLate = !d.isBefore(LocalTime.of(21, 0)) || d.isBefore(LocalTime.of(3, 0))
        val arrivesMorning = !a.isBefore(LocalTime.of(4, 0)) && a.isBefore(LocalTime.of(11, 0))
        return departsLate && arrivesMorning
    }
}
