package dev.waypoint.core.common

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.time.Countdown
import java.time.Duration
import org.junit.Test

class CountdownTest {
    @Test fun formats() {
        assertThat(Countdown.format(Duration.ofMinutes(134))).isEqualTo("2h 14m")
        assertThat(Countdown.format(Duration.ofHours(76))).isEqualTo("3d 4h")
        assertThat(Countdown.format(Duration.ofDays(2))).isEqualTo("2d")
        assertThat(Countdown.format(Duration.ofMinutes(14).plusSeconds(59))).isEqualTo("14m")
        assertThat(Countdown.format(Duration.ofSeconds(20))).isEqualTo("<1m")
        assertThat(Countdown.format(Duration.ZERO)).isEqualTo("now")
        assertThat(Countdown.format(Duration.ofMinutes(-5))).isEqualTo("now")
    }

    @Test fun durations() {
        assertThat(Countdown.formatDuration(Duration.ofMinutes(65))).isEqualTo("1h 5m")
        assertThat(Countdown.formatDuration(Duration.ofMinutes(120))).isEqualTo("2h")
        assertThat(Countdown.formatDuration(Duration.ofMinutes(-35))).isEqualTo("35m")
    }
}
