package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.budget.BudgetLevel
import dev.waypoint.core.domain.budget.BudgetPolicy
import dev.waypoint.core.domain.budget.BudgetStatus
import dev.waypoint.core.domain.ident.FlightIdentParser
import dev.waypoint.core.domain.notify.Delivery
import dev.waypoint.core.domain.notify.NotificationPolicy
import dev.waypoint.core.domain.seat.SeatTypeInference
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.QuietHours
import dev.waypoint.core.model.SeatType
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class BudgetPolicyTest {
    @Test fun levels() {
        assertThat(BudgetPolicy.levelFor(0.0, 5.0)).isEqualTo(BudgetLevel.NORMAL)
        assertThat(BudgetPolicy.levelFor(3.99, 5.0)).isEqualTo(BudgetLevel.NORMAL)
        assertThat(BudgetPolicy.levelFor(4.0, 5.0)).isEqualTo(BudgetLevel.CONSERVE)
        assertThat(BudgetPolicy.levelFor(5.0, 5.0)).isEqualTo(BudgetLevel.EXHAUSTED)
        assertThat(BudgetPolicy.levelFor(7.0, 5.0)).isEqualTo(BudgetLevel.EXHAUSTED)
        assertThat(BudgetPolicy.levelFor(0.0, 0.0)).isEqualTo(BudgetLevel.EXHAUSTED)
    }

    @Test fun status() {
        val s = BudgetStatus(spentUsd = 1.25, budgetUsd = 5.0)
        assertThat(s.fraction).isWithin(1e-9).of(0.25)
        assertThat(s.remainingUsd).isWithin(1e-9).of(3.75)
        assertThat(BudgetStatus(6.0, 5.0).remainingUsd).isEqualTo(0.0)
    }
}

class FlightIdentParserTest {
    @Test fun iata() {
        val i = FlightIdentParser.parse("qf71")!!
        assertThat(i.airlineIata).isEqualTo("QF")
        assertThat(i.number).isEqualTo("71")
        assertThat(i.display).isEqualTo("QF71")
    }

    @Test fun `icao with space`() {
        val i = FlightIdentParser.parse(" QFA 71 ")!!
        assertThat(i.airlineIcao).isEqualTo("QFA")
        assertThat(i.providerQuery).isEqualTo("QFA71")
    }

    @Test fun `digit airline codes`() {
        assertThat(FlightIdentParser.parse("5J891")!!.airlineIata).isEqualTo("5J")
        assertThat(FlightIdentParser.parse("U2 8215")!!.number).isEqualTo("8215")
    }

    @Test fun `leading zeros stripped and suffix kept`() {
        assertThat(FlightIdentParser.parse("PR0218")!!.number).isEqualTo("218")
        assertThat(FlightIdentParser.parse("BA 123A")!!.number).isEqualTo("123A")
        assertThat(FlightIdentParser.parse("XX-12")!!.number).isEqualTo("12")
    }

    @Test fun rejects() {
        assertThat(FlightIdentParser.parse("")).isNull()
        assertThat(FlightIdentParser.parse("1234")).isNull()
        assertThat(FlightIdentParser.parse("QF")).isNull()
        assertThat(FlightIdentParser.parse("QF12345")).isNull()
        assertThat(FlightIdentParser.parse("hello world")).isNull()
    }
}

class SeatTypeInferenceTest {
    @Test fun narrowbody() {
        assertThat(SeatTypeInference.infer("23A", "3-3")).isEqualTo(SeatType.WINDOW)
        assertThat(SeatTypeInference.infer("23B", "3-3")).isEqualTo(SeatType.MIDDLE)
        assertThat(SeatTypeInference.infer("23C", "3-3")).isEqualTo(SeatType.AISLE)
        assertThat(SeatTypeInference.infer("23D", "3-3")).isEqualTo(SeatType.AISLE)
        assertThat(SeatTypeInference.infer("23E", "3-3")).isEqualTo(SeatType.MIDDLE)
        assertThat(SeatTypeInference.infer("23f", "3-3")).isEqualTo(SeatType.WINDOW)
    }

    @Test fun widebody() {
        assertThat(SeatTypeInference.infer("40A", "3-4-3")).isEqualTo(SeatType.WINDOW)
        assertThat(SeatTypeInference.infer("40D", "3-4-3")).isEqualTo(SeatType.AISLE)
        assertThat(SeatTypeInference.infer("40E", "3-4-3")).isEqualTo(SeatType.MIDDLE)
        assertThat(SeatTypeInference.infer("40G", "3-4-3")).isEqualTo(SeatType.AISLE)
        assertThat(SeatTypeInference.infer("40K", "3-4-3")).isEqualTo(SeatType.WINDOW)
    }

    @Test fun `business 1-2-1`() {
        assertThat(SeatTypeInference.infer("5A", "1-2-1")).isEqualTo(SeatType.WINDOW)
        assertThat(SeatTypeInference.infer("5B", "1-2-1")).isEqualTo(SeatType.AISLE)
        assertThat(SeatTypeInference.infer("5D", "1-2-1")).isEqualTo(SeatType.WINDOW)
    }

    @Test fun `letter outside layout falls back`() {
        // 2-4-2 lettered A C D E F G H K: K is a window.
        assertThat(SeatTypeInference.infer("30K", "2-4-2")).isEqualTo(SeatType.WINDOW)
        assertThat(SeatTypeInference.infer("30A", null)).isEqualTo(SeatType.WINDOW)
        assertThat(SeatTypeInference.infer("30C", null)).isEqualTo(SeatType.UNKNOWN)
    }

    @Test fun `garbage seat`() {
        assertThat(SeatTypeInference.infer("window", "3-3")).isEqualTo(SeatType.UNKNOWN)
        assertThat(SeatTypeInference.parse("12I")).isNull()
        assertThat(SeatTypeInference.parse(" 7 c ")!!.row).isEqualTo(7)
    }
}

class NotificationPolicyTest {
    private val perth = ZoneId.of("Australia/Perth")
    private val quiet = QuietHours(enabled = true, start = LocalTime.of(22, 0), end = LocalTime.of(7, 0))
    private val night = Instant.parse("2026-03-10T15:30:00Z") // 23:30 Perth
    private val day = Instant.parse("2026-03-10T04:00:00Z") // 12:00 Perth

    @Test fun `wrapping window`() {
        assertThat(NotificationPolicy.isQuiet(LocalTime.of(23, 0), quiet)).isTrue()
        assertThat(NotificationPolicy.isQuiet(LocalTime.of(6, 59), quiet)).isTrue()
        assertThat(NotificationPolicy.isQuiet(LocalTime.of(7, 0), quiet)).isFalse()
        assertThat(NotificationPolicy.isQuiet(LocalTime.of(12, 0), quiet)).isFalse()
    }

    @Test fun `non wrapping window`() {
        val q = QuietHours(true, LocalTime.of(1, 0), LocalTime.of(5, 0))
        assertThat(NotificationPolicy.isQuiet(LocalTime.of(3, 0), q)).isTrue()
        assertThat(NotificationPolicy.isQuiet(LocalTime.of(5, 0), q)).isFalse()
    }

    @Test fun `delay at night is silent, by day alerts`() {
        assertThat(NotificationPolicy.delivery(FlightEventType.DELAY, night, perth, quiet, null)).isEqualTo(Delivery.SILENT)
        assertThat(NotificationPolicy.delivery(FlightEventType.DELAY, day, perth, quiet, null)).isEqualTo(Delivery.ALERT)
    }

    @Test fun `cancellation always alerts`() {
        assertThat(NotificationPolicy.delivery(FlightEventType.CANCELLED, night, perth, quiet, null)).isEqualTo(Delivery.ALERT)
    }

    @Test fun `gate change alerts only within 4h of departure`() {
        val soon = night.plusSeconds(3 * 3600)
        val later = night.plusSeconds(6 * 3600)
        assertThat(NotificationPolicy.delivery(FlightEventType.GATE_CHANGE, night, perth, quiet, soon)).isEqualTo(Delivery.ALERT)
        assertThat(NotificationPolicy.delivery(FlightEventType.GATE_CHANGE, night, perth, quiet, later)).isEqualTo(Delivery.SILENT)
    }

    @Test fun `disabled quiet hours always alert`() {
        assertThat(NotificationPolicy.delivery(FlightEventType.DELAY, night, perth, quiet.copy(enabled = false), null)).isEqualTo(Delivery.ALERT)
    }
}
