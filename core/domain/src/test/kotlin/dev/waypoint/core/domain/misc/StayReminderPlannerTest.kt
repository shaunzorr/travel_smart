package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.reminders.StayReminderPlanner
import dev.waypoint.core.domain.reminders.StayReminderType
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings
import dev.waypoint.core.model.Stay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class StayReminderPlannerTest {
    private val tyo = ZoneId.of("Asia/Tokyo")
    private val stay = Stay(
        id = 5, tripId = 1, name = "Hotel Gracery", address = "Kabukicho", confirmation = "GR8812",
        checkIn = LocalDate.of(2026, 12, 10), checkOut = LocalDate.of(2026, 12, 14),
        checkInTime = LocalTime.of(14, 0), checkOutTime = LocalTime.of(10, 0), timeZone = tyo, createdAt = Instant.EPOCH,
    )
    private val before = Instant.parse("2026-12-01T00:00:00Z")

    @Test fun `check-in at the booked time, check-out an hour before the booked deadline, in the stay's zone`() {
        val r = StayReminderPlanner.plan(stay, before, use24Hour = true).associateBy { it.type }
        assertThat(r.getValue(StayReminderType.CHECK_IN).at).isEqualTo(Instant.parse("2026-12-10T05:00:00Z")) // 14:00 JST
        assertThat(r.getValue(StayReminderType.CHECK_IN).text).contains("14:00")
        assertThat(r.getValue(StayReminderType.CHECK_IN).text).contains("GR8812")
        assertThat(r.getValue(StayReminderType.CHECK_OUT).at).isEqualTo(Instant.parse("2026-12-14T00:00:00Z")) // 09:00 JST
        assertThat(r.getValue(StayReminderType.CHECK_OUT).title).isEqualTo("Check out of Hotel Gracery by 10:00")
    }

    @Test fun `no booked times falls back to typical times and says so`() {
        val r = StayReminderPlanner.plan(stay.copy(checkInTime = null, checkOutTime = null), before, use24Hour = true).associateBy { it.type }
        assertThat(r.getValue(StayReminderType.CHECK_IN).at).isEqualTo(Instant.parse("2026-12-10T06:00:00Z")) // 15:00 JST
        assertThat(r.getValue(StayReminderType.CHECK_IN).text).contains("usually")
    }

    @Test fun `respects switches and skips the past`() {
        val off = NotificationSettings(setOf(NotificationKind.STAY_CHECK_OUT))
        assertThat(StayReminderPlanner.plan(stay, before, true, off).map { it.type }).containsExactly(StayReminderType.CHECK_IN)
        assertThat(StayReminderPlanner.plan(stay, Instant.parse("2026-12-12T00:00:00Z"), true).map { it.type }).containsExactly(StayReminderType.CHECK_OUT)
    }
}
