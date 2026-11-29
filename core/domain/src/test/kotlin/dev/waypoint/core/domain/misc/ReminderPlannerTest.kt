package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.reminders.ReminderPlanner
import dev.waypoint.core.domain.reminders.ReminderType
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings
import dev.waypoint.core.model.ReminderSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

class ReminderPlannerTest {
    private val per = AirportPoint("PER", "YPPH", null, "Perth", ZoneId.of("Australia/Perth"))
    private val mnl = AirportPoint("MNL", "RPLL", null, "Manila", ZoneId.of("Asia/Manila"))
    private val dep = Instant.parse("2026-03-10T15:55:00Z") // 23:55 Perth
    private val now = Instant.parse("2026-03-08T00:00:00Z")

    private fun flight(airline: String = "PR", depEst: Instant = dep, status: FlightStatus = FlightStatus.SCHEDULED, gate: String? = null) = Flight(
        id = 7, ident = FlightIdent(airline, null, "218"), localDepartureDate = LocalDate.of(2026, 3, 10),
        origin = per, destination = mnl,
        live = FlightLiveData(status, EventTimes(dep, depEst), EventTimes(dep.plusSeconds(5 * 3600)), departureGate = gate, departureTerminal = "1"),
        createdAt = now,
    )

    private fun at(r: List<dev.waypoint.core.domain.reminders.Reminder>, t: ReminderType) = r.single { it.type == t }.at

    @Test fun `default schedule`() {
        val r = ReminderPlanner.plan(flight(), null, ReminderSettings(), now, use24Hour = false)
        assertThat(at(r, ReminderType.CHECK_IN)).isEqualTo(dep.minus(Duration.ofHours(24)))
        assertThat(at(r, ReminderType.LEAVE_FOR_AIRPORT)).isEqualTo(dep.minus(Duration.ofMinutes(150)))
        assertThat(at(r, ReminderType.BOARDING_SOON)).isEqualTo(dep.minus(Duration.ofMinutes(45)))
        assertThat(r.single { it.type == ReminderType.LEAVE_FOR_AIRPORT }.text).isEqualTo("Leave now for PR218: departs 11:55 PM · 30 min drive · Terminal 1")
        assertThat(r.single { it.type == ReminderType.CHECK_IN }.link).contains("google.com/search")
    }

    @Test fun `48h airlines and booking override`() {
        assertThat(at(ReminderPlanner.plan(flight("EK"), null, ReminderSettings(), now, false), ReminderType.CHECK_IN)).isEqualTo(dep.minus(Duration.ofHours(48)))
        val custom = Instant.parse("2026-03-09T03:00:00Z")
        val r = ReminderPlanner.plan(flight(), Booking(7, checkInOpensAt = custom), ReminderSettings(), now, false)
        assertThat(at(r, ReminderType.CHECK_IN)).isEqualTo(custom)
    }

    @Test fun `leave time follows delays and per-flight overrides`() {
        val delayed = flight(depEst = dep.plusSeconds(3600))
        val r = ReminderPlanner.plan(delayed, Booking(7, leaveBufferMinutes = 90, driveMinutes = 45, seat = "23A"), ReminderSettings(), now, false)
        assertThat(at(r, ReminderType.LEAVE_FOR_AIRPORT)).isEqualTo(dep.plusSeconds(3600).minus(Duration.ofMinutes(135)))
        assertThat(r.single { it.type == ReminderType.LEAVE_FOR_AIRPORT }.text).contains("(delayed)")
        assertThat(r.single { it.type == ReminderType.BOARDING_SOON }.text).contains("Seat 23A")
    }

    @Test fun `past times, disabled types, departed and cancelled are dropped`() {
        val late = dep.minus(Duration.ofHours(2))
        assertThat(ReminderPlanner.plan(flight(), null, ReminderSettings(), late, false).map { it.type }).containsExactly(ReminderType.BOARDING_SOON)
        assertThat(ReminderPlanner.plan(flight(), null, ReminderSettings(), now, false, NotificationSettings(setOf(NotificationKind.CHECK_IN_OPENS, NotificationKind.LEAVE_FOR_AIRPORT, NotificationKind.BOARDING_SOON)))).isEmpty()
        assertThat(ReminderPlanner.plan(flight(status = FlightStatus.DEPARTED), null, ReminderSettings(), now, false)).isEmpty()
        assertThat(ReminderPlanner.plan(flight(status = FlightStatus.CANCELLED), null, ReminderSettings(), now, false)).isEmpty()
    }

    @Test fun passport() {
        val d = LocalDate.of(2026, 3, 10)
        assertThat(ReminderPlanner.passportWarning(LocalDate.of(2026, 8, 1), d, international = true)).isTrue()
        assertThat(ReminderPlanner.passportWarning(LocalDate.of(2026, 9, 11), d, international = true)).isFalse()
        assertThat(ReminderPlanner.passportWarning(LocalDate.of(2026, 8, 1), d, international = false)).isFalse()
        assertThat(ReminderPlanner.passportWarning(null, d, international = true)).isFalse()
    }
}
