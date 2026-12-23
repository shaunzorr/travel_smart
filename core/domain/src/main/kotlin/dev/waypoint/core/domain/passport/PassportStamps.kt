package dev.waypoint.core.domain.passport

import dev.waypoint.core.domain.stats.DateRange
import dev.waypoint.core.model.Airport
import dev.waypoint.core.model.Flight
import java.time.LocalDate
import java.util.Locale

/** One entry stamp: arriving in [countryCode] on [date]. */
data class PassportStamp(
    val flightId: Long,
    val countryCode: String,
    val countryName: String,
    val date: LocalDate,
    val airportCode: String,
    val city: String,
    val flightLabel: String,
)

data class Passport(val stamps: List<PassportStamp>) {
    val countries: Int get() = stamps.map { it.countryCode }.toSet().size
}

/**
 * A passport is stamped when you arrive in a country other than the one you flew from, so
 * domestic flights add nothing and coming home stamps your home country, as at a real border.
 * Pure: airports (for countries) come in as a lookup. Stamps are in travel order.
 */
object PassportStamps {
    fun build(flights: List<Flight>, airports: (String) -> Airport?, range: DateRange = DateRange.ALL): Passport {
        val stamps = flights.asSequence()
            .filter { !it.live.isCancelled }
            .mapNotNull { f ->
                val from = airports(f.origin.code)?.countryCode ?: return@mapNotNull null
                val to = airports(f.destination.code) ?: return@mapNotNull null
                if (from == to.countryCode) return@mapNotNull null
                // A diverted flight entered wherever it actually landed; skip it rather than guess.
                if (f.live.divertedTo != null) return@mapNotNull null
                val landed = f.live.arrival.actual ?: f.live.arrival.best
                val date = landed?.atZone(to.timeZone)?.toLocalDate() ?: f.localDepartureDate
                PassportStamp(f.id, to.countryCode, countryName(to.countryCode), date, to.code, f.destination.displayCity, f.label)
            }
            .filter { it.date in range }
            .sortedWith(compareBy({ it.date }, { it.flightId }))
            .toList()
        return Passport(stamps)
    }

    /** English country name from an ISO 3166 code; the code itself if the platform doesn't know it. */
    fun countryName(code: String): String =
        Locale("", code).getDisplayCountry(Locale.ENGLISH).takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) } ?: code
}
