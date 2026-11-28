package dev.waypoint.core.bcbp

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test

class BcbpParserTest {
    private val today = LocalDate.of(2026, 3, 1)

    private fun ok(s: String, ref: LocalDate = today) = (BcbpParser.parse(s, ref) as BcbpResult.Success).pass
    private fun fail(s: String) = BcbpParser.parse(s, today) as BcbpResult.Failure

    /** IATA Resolution 792 example (mandatory fields only). */
    private val iataExample = "M1DESMARAIS/LUC       EABC123 YULFRAAC 0834 326J001A0025 100"

    // PR218 PER→MNL, 10 Mar 2026 (day 069), seat 23A, economy, with v6 conditional data:
    // unique: paxDesc 0, source W, bpSource W, issue 6067 (8 Mar 2026), docType B, issuer "PR ", bag tags blank
    // repeated: airline 079, serial 1234567890, selectee 0, intlDoc 0, marketing "QF ", ff airline/number blank.
    private val unique = "0WW6067BPR " + " ".repeat(13)                // 24 chars = 0x18
    private val repeated = "079" + "1234567890" + "0" + "0" + "QF " + "   " + " ".repeat(16) // 39 = 0x27
    private val cond = ">6" + "18" + unique + "27" + repeated
    private val pr218 = "M1SMITH/JOHN MR       EXYZ789 PERMNLPR 0218 069Y023A0042 1" +
        cond.length.toString(16).uppercase().padStart(2, '0') + cond

    @Test fun `iata example`() {
        val p = ok(iataExample)
        assertThat(p.electronicTicket).isTrue()
        val l = p.legs.single()
        assertThat(l.bookingReference).isEqualTo("ABC123")
        assertThat(l.from).isEqualTo("YUL")
        assertThat(l.to).isEqualTo("FRA")
        assertThat(l.carrier).isEqualTo("AC")
        assertThat(l.flightNumber).isEqualTo("834")
        assertThat(l.flightDesignator).isEqualTo("AC834")
        assertThat(l.julianDay).isEqualTo(326)
        assertThat(l.compartment).isEqualTo('J')
        assertThat(l.cabin).isEqualTo(Cabin.BUSINESS)
        assertThat(l.seat).isEqualTo("1A")
        assertThat(l.checkInSequence).isEqualTo("25")
    }

    @Test fun `iata example date resolves to the closest year`() {
        // Day 326 = 22 Nov. From 1 Mar 2026 the closest is 22 Nov 2025 (old screenshot).
        assertThat(ok(iataExample).legs.single().date).isEqualTo(LocalDate.of(2025, 11, 22))
        // From 1 Oct 2026, it's the upcoming 22 Nov 2026.
        assertThat(ok(iataExample, LocalDate.of(2026, 10, 1)).legs.single().date).isEqualTo(LocalDate.of(2026, 11, 22))
    }

    @Test fun `conditional data gives issue date, marketing carrier and exact year`() {
        val p = ok(pr218, ref = LocalDate.of(2026, 12, 30))
        assertThat(p.issueDate).isEqualTo(LocalDate.of(2026, 3, 8))
        val l = p.legs.single()
        assertThat(l.date).isEqualTo(LocalDate.of(2026, 3, 10)) // issue date wins over "closest to today"
        assertThat(l.flightDesignator).isEqualTo("PR218")
        assertThat(l.seat).isEqualTo("23A")
        assertThat(l.cabin).isEqualTo(Cabin.ECONOMY)
        assertThat(l.marketingCarrier).isEqualTo("QF")
        assertThat(l.bookingReference).isEqualTo("XYZ789")
    }

    @Test fun `multi-leg pass`() {
        val leg1 = "ABC123 CEBMNL5J 0241 069Y012C0001 100"
        val leg2 = "ABC123 MNLPER5J 0251 069Y030F0002 100"
        val p = ok("M2DOE/JANE            E$leg1$leg2")
        assertThat(p.legs.map { "${it.from}-${it.to} ${it.flightDesignator} ${it.seat}" })
            .containsExactly("CEB-MNL 5J241 12C", "MNL-PER 5J251 30F").inOrder()
    }

    @Test fun `issue date in December, flight in January rolls into next year`() {
        // issued day 360 of 2025 (digit 5), flight day 005 -> 5 Jan 2026
        val unique = "0WW5360BPR " + " ".repeat(13)
        val c = ">6" + "18" + unique
        val s = "M1DOE/JANE            EABC123 PERSINSQ 0216 005Y014A0001 1" + c.length.toString(16).uppercase().padStart(2, '0') + c
        val p = ok(s, LocalDate.of(2026, 1, 2))
        assertThat(p.issueDate).isEqualTo(LocalDate.of(2025, 12, 26))
        assertThat(p.legs.single().date).isEqualTo(LocalDate.of(2026, 1, 5))
    }

    @Test fun `unassigned seat and odd flight numbers`() {
        val s = "M1DOE/JANE            EABC123 PERSINSQ 216A 069YGATE0001 100"
        val l = ok(s).legs.single()
        assertThat(l.seat).isNull()
        assertThat(l.flightNumber).isEqualTo("216A")
    }

    @Test fun `trailing security section and newline are tolerated`() {
        assertThat(ok("$iataExample^164GIWVC5EH7JNT684FVNJ91W2QA4DVN5J8K4F0L0GEQ3DF5TGBN8709HKT5D3DW3GBHFCVHMY7J5T6HFR41W2QA4DVN5J8K4F0L0GE\n").legs).hasSize(1)
    }

    @Test fun `julian edge cases`() {
        assertThat(JulianDates.resolve(1, LocalDate.of(2026, 12, 28))).isEqualTo(LocalDate.of(2027, 1, 1))
        assertThat(JulianDates.resolve(365, LocalDate.of(2026, 1, 3))).isEqualTo(LocalDate.of(2025, 12, 31))
        // Day 366 only exists in leap years: from 2027 the nearest is 31 Dec 2028.
        assertThat(JulianDates.resolve(366, LocalDate.of(2027, 6, 1))).isEqualTo(LocalDate.of(2028, 12, 31))
        assertThat(JulianDates.resolveIssue("6067", LocalDate.of(2026, 3, 9))).isEqualTo(LocalDate.of(2026, 3, 8))
        assertThat(JulianDates.resolveIssue("x067", LocalDate.of(2026, 3, 9))).isNull()
    }

    @Test fun cabins() {
        assertThat(BcbpParser.cabinFor('F')).isEqualTo(Cabin.FIRST)
        assertThat(BcbpParser.cabinFor('C')).isEqualTo(Cabin.BUSINESS)
        assertThat(BcbpParser.cabinFor('W')).isEqualTo(Cabin.PREMIUM_ECONOMY)
        assertThat(BcbpParser.cabinFor('M')).isEqualTo(Cabin.ECONOMY)
    }

    @Test fun rejects() {
        assertThat(fail("hello").reason).contains("Too short")
        assertThat(fail("X" + iataExample.drop(1)).reason).contains("Not an IATA BCBP")
        assertThat(fail("M3" + iataExample.drop(2)).reason).contains("truncated")
        assertThat(fail(iataExample.replace("326", "999")).reason).contains("invalid date")
    }
}
