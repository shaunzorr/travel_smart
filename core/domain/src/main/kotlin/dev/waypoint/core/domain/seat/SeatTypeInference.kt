package dev.waypoint.core.domain.seat

import dev.waypoint.core.model.SeatType

/**
 * Infers window/middle/aisle from a seat like "23A" and a cabin layout like "3-4-3".
 *
 * Seat letters are assigned left to right skipping I (and usually O). When the letter
 * count doesn't match the layout (airlines skip letters, e.g. 2-4-2 lettered A C D E F G H K),
 * we fall back to the outermost-letters rule: the lowest letter seen is a window and
 * the highest standard letter (F for narrowbodies, K for widebodies) is a window.
 */
object SeatTypeInference {

    private val seatRegex = Regex("""^\s*(\d{1,3})\s*([A-HJ-NP-Z])\s*$""", RegexOption.IGNORE_CASE)
    private const val STANDARD_LETTERS = "ABCDEFGHJK"

    data class ParsedSeat(val row: Int, val letter: Char)

    fun parse(seat: String): ParsedSeat? {
        val m = seatRegex.matchEntire(seat) ?: return null
        return ParsedSeat(m.groupValues[1].toInt(), m.groupValues[2].uppercase().single())
    }

    fun infer(seat: String, layout: String?): SeatType {
        val parsed = parse(seat) ?: return SeatType.UNKNOWN
        val groups = layout?.split('-')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.isNotEmpty() }
            ?: return fallback(parsed.letter)
        val total = groups.sum()
        val letters = STANDARD_LETTERS.take(total)
        val index = letters.indexOf(parsed.letter)
        if (index < 0) return fallback(parsed.letter, widebody = groups.size > 2)
        return classify(index, groups)
    }

    /** Position-based classification within the layout's seat groups. */
    internal fun classify(index: Int, groups: List<Int>): SeatType {
        val total = groups.sum()
        if (index == 0 || index == total - 1) return SeatType.WINDOW
        var start = 0
        for (size in groups) {
            val end = start + size - 1
            if (index in start..end) {
                return if (index == start || index == end) SeatType.AISLE else SeatType.MIDDLE
            }
            start = end + 1
        }
        return SeatType.UNKNOWN
    }

    private fun fallback(letter: Char, widebody: Boolean = false): SeatType = when (letter) {
        'A' -> SeatType.WINDOW
        'K' -> SeatType.WINDOW
        'F' -> if (widebody) SeatType.UNKNOWN else SeatType.WINDOW
        else -> SeatType.UNKNOWN
    }
}
