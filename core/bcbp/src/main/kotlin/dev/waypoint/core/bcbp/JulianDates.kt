package dev.waypoint.core.bcbp

import java.time.LocalDate
import java.time.Year

/**
 * BCBP dates are day-of-year without a year. Resolution order:
 * 1. If the pass carries an issue date, the flight is the first occurrence of that day on or
 *    after the issue date (passes are issued before the flight).
 * 2. Otherwise pick the year that puts the date closest to [reference] (today). That handles
 *    an upcoming flight (this year or early next year) and an old screenshot (last year) alike.
 */
object JulianDates {
    fun resolve(julian: Int, reference: LocalDate, issueDate: LocalDate? = null): LocalDate {
        require(julian in 1..366) { "Julian day out of range: $julian" }
        if (issueDate != null) {
            var y = issueDate.year
            repeat(2) {
                val d = dayOf(y, julian)
                if (d != null && !d.isBefore(issueDate)) return d
                y++
            }
        }
        return (reference.year - 1..reference.year + 1)
            .mapNotNull { dayOf(it, julian) }
            .minBy { kotlin.math.abs(it.toEpochDay() - reference.toEpochDay()) }
    }

    /** Issue date field: last digit of the year + day of year, e.g. "6070" → 11 Mar 2026 (if near 2026). */
    fun resolveIssue(field: String, reference: LocalDate): LocalDate? {
        if (field.length != 4 || !field.all(Char::isDigit)) return null
        val yearDigit = field[0].digitToInt()
        val julian = field.substring(1).toInt()
        if (julian !in 1..366) return null
        // The most recent year ending in that digit that isn't after next year.
        var y = reference.year + 1
        while (y % 10 != yearDigit) y--
        return dayOf(y, julian) ?: dayOf(y - 10, julian)
    }

    private fun dayOf(year: Int, julian: Int): LocalDate? =
        if (julian == 366 && !Year.isLeap(year.toLong())) null else LocalDate.ofYearDay(year, julian)
}
