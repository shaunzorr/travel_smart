package dev.waypoint.core.common

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.time.ZoneMath
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Test

class ZoneMathTest {
    private val perth = ZoneId.of("Australia/Perth")
    private val manila = ZoneId.of("Asia/Manila")
    private val sydney = ZoneId.of("Australia/Sydney")
    private val london = ZoneId.of("Europe/London")

    @Test fun `perth and manila share an offset`() {
        val d = ZoneMath.offsetDifference(perth, manila, Instant.parse("2026-06-01T00:00:00Z"))
        assertThat(d).isEqualTo(Duration.ZERO)
        assertThat(ZoneMath.describeOffset(d)).isEqualTo("same time")
    }

    @Test fun `sydney offset vs perth changes with sydney DST`() {
        val winter = ZoneMath.offsetDifference(perth, sydney, Instant.parse("2026-07-01T00:00:00Z"))
        val summer = ZoneMath.offsetDifference(perth, sydney, Instant.parse("2026-12-01T00:00:00Z"))
        assertThat(winter).isEqualTo(Duration.ofHours(2))
        assertThat(summer).isEqualTo(Duration.ofHours(3))
    }

    @Test fun `negative offsets with minutes are described`() {
        val adelaide = ZoneId.of("Australia/Adelaide")
        val d = ZoneMath.offsetDifference(adelaide, perth, Instant.parse("2026-07-01T00:00:00Z"))
        assertThat(ZoneMath.describeOffset(d)).isEqualTo("−1h 30m")
    }

    @Test fun `local wall time resolves to correct instant`() {
        val i = ZoneMath.localToInstant(LocalDate.of(2026, 3, 10), LocalTime.of(23, 55), perth)
        assertThat(i).isEqualTo(Instant.parse("2026-03-10T15:55:00Z"))
    }

    @Test fun `spring-forward gap shifts later`() {
        // London clocks jump 01:00 -> 02:00 on 29 Mar 2026.
        val i = ZoneMath.localToInstant(LocalDate.of(2026, 3, 29), LocalTime.of(1, 30), london)
        assertThat(i).isEqualTo(Instant.parse("2026-03-29T01:30:00Z"))
    }

    @Test fun `overnight flight arrives next local day`() {
        // PER 23:55 -> MNL 05:20 next day.
        val dep = Instant.parse("2026-03-10T15:55:00Z")
        val arr = Instant.parse("2026-03-10T21:20:00Z")
        assertThat(ZoneMath.dayShift(dep, perth, arr, manila)).isEqualTo(1)
    }
}
