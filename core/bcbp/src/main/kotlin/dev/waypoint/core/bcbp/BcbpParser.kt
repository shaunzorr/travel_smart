package dev.waypoint.core.bcbp

import java.time.LocalDate

sealed interface BcbpResult {
    data class Success(val pass: BoardingPass) : BcbpResult
    data class Failure(val reason: String) : BcbpResult
}

/**
 * Parses IATA BCBP (M-format) strings as read from PDF417 / Aztec / QR barcodes.
 *
 * Layout (Resolution 792, version 6+), offsets 0-based:
 * ```
 * Unique mandatory   M(1) legs(1) name(20) eTicket(1)
 * Per leg (37)       PNR(7) from(3) to(3) carrier(3) flight(5) julian(3) compartment(1)
 *                    seat(4) checkInSeq(5) status(1) conditionalSize(2, hex)
 * Conditional        first leg: '>' version(1) uniqueSize(2 hex) [paxDesc(1) source(1) bpSource(1)
 *                    issueDate(4) docType(1) issuer(3) bagTags(13…)] then repeated block:
 *                    repSize(2 hex) airlineNumeric(3) serial(10) selectee(1) intlDoc(1)
 *                    marketingCarrier(3) ffAirline(3) ffNumber(16) …
 * ```
 * Conditional sections are walked by their declared sizes and everything optional is
 * best-effort: a malformed optional field never fails a pass whose mandatory data is fine.
 */
object BcbpParser {
    private const val HEADER = 23
    private const val LEG = 37

    fun parse(raw: String, reference: LocalDate = LocalDate.now()): BcbpResult {
        val s = raw.trimEnd('\n', '\r')
        if (s.length < HEADER + LEG) return BcbpResult.Failure("Too short for a boarding pass (${s.length} chars)")
        if (s[0] != 'M') return BcbpResult.Failure("Not an IATA BCBP (format code '${s[0]}')")
        val legCount = s[1].digitToIntOrNull() ?: return BcbpResult.Failure("Invalid leg count '${s[1]}'")
        if (legCount !in 1..4) return BcbpResult.Failure("Unsupported leg count $legCount")
        val eTicket = s[22] == 'E'

        data class RawLeg(val fields: String, val conditional: String)
        val raws = mutableListOf<RawLeg>()
        var pos = HEADER
        for (i in 0 until legCount) {
            if (pos + LEG > s.length) return BcbpResult.Failure("Leg ${i + 1} is truncated")
            val fields = s.substring(pos, pos + LEG)
            val condSize = fields.substring(35, 37).trim().ifEmpty { "0" }.toIntOrNull(16)
                ?: return BcbpResult.Failure("Leg ${i + 1} has a bad conditional size '${fields.substring(35, 37)}'")
            pos += LEG
            val end = minOf(pos + condSize, s.length)
            raws += RawLeg(fields, s.substring(pos, end))
            pos = end
        }

        // Unique conditional data lives at the start of the first leg's conditional section.
        var issueDate: LocalDate? = null
        val marketing = mutableListOf<String?>()
        raws.forEachIndexed { i, r ->
            var c = r.conditional
            if (i == 0 && c.startsWith(">") && c.length >= 4) {
                val uniqueSize = c.substring(2, 4).toIntOrNull(16) ?: 0
                val unique = c.drop(4).take(uniqueSize)
                if (unique.length >= 7) issueDate = JulianDates.resolveIssue(unique.substring(3, 7), reference)
                c = c.drop(4 + uniqueSize)
            }
            marketing += repeatedMarketingCarrier(c)
        }

        val legs = raws.mapIndexed { i, r ->
            val f = r.fields
            val julian = f.substring(21, 24).trim().toIntOrNull()?.takeIf { it in 1..366 }
                ?: return BcbpResult.Failure("Leg ${i + 1} has an invalid date '${f.substring(21, 24)}'")
            val compartment = f[24]
            BoardingPassLeg(
                bookingReference = f.substring(0, 7).trim(),
                from = f.substring(7, 10).trim(),
                to = f.substring(10, 13).trim(),
                carrier = f.substring(13, 16).trim(),
                flightNumber = normaliseFlightNumber(f.substring(16, 21)),
                julianDay = julian,
                date = JulianDates.resolve(julian, reference, issueDate),
                compartment = compartment,
                cabin = cabinFor(compartment),
                seat = normaliseSeat(f.substring(25, 29)),
                checkInSequence = f.substring(29, 34).trim().trimStart('0').ifEmpty { null },
                marketingCarrier = marketing.getOrNull(i)?.takeIf { it != f.substring(13, 16).trim() },
            )
        }
        if (legs.any { it.from.length != 3 || it.to.length != 3 || it.carrier.isEmpty() }) {
            return BcbpResult.Failure("Missing airport or airline codes")
        }
        return BcbpResult.Success(BoardingPass(legs, eTicket, issueDate))
    }

    /** Marketing carrier sits at offset 17..20 of the repeated conditional block (after its 2-char size). */
    private fun repeatedMarketingCarrier(c: String): String? {
        if (c.length < 2) return null
        val size = c.substring(0, 2).toIntOrNull(16) ?: return null
        val block = c.drop(2).take(size)
        if (block.length < 18) return null
        return block.substring(15, 18).trim().ifEmpty { null }
    }

    internal fun normaliseFlightNumber(raw: String): String {
        val t = raw.trim()
        val digits = t.takeWhile(Char::isDigit).trimStart('0').ifEmpty { "0" }
        val suffix = t.dropWhile(Char::isDigit).trim()
        return digits + suffix
    }

    internal fun normaliseSeat(raw: String): String? {
        val t = raw.trim().uppercase()
        val m = Regex("""^0*(\d{1,3})([A-Z])$""").matchEntire(t) ?: return null
        return m.groupValues[1] + m.groupValues[2]
    }

    /** Compartment letters vary by airline; this is the common IATA mapping. */
    internal fun cabinFor(c: Char): Cabin = when (c.uppercaseChar()) {
        'F', 'A', 'P' -> Cabin.FIRST
        'J', 'C', 'D', 'I', 'Z', 'R' -> Cabin.BUSINESS
        'W', 'E', 'T' -> Cabin.PREMIUM_ECONOMY
        else -> Cabin.ECONOMY
    }
}
