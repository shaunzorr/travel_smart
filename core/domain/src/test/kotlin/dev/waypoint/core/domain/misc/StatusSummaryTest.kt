package dev.waypoint.core.domain.misc

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.domain.status.StatusSummaries
import dev.waypoint.core.domain.status.StatusTone
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import java.time.Instant
import org.junit.Test

class StatusSummaryTest {
    private val dep = Instant.parse("2026-03-10T15:55:00Z")
    private val arr = Instant.parse("2026-03-10T21:20:00Z")
    private fun live(depEst: Long = 0, arrEst: Long = 0) =
        FlightLiveData(FlightStatus.SCHEDULED, EventTimes(dep, dep.plusSeconds(depEst * 60)), EventTimes(arr, arr.plusSeconds(arrEst * 60)))

    @Test fun `on time`() = assertThat(StatusSummaries.of(live()).tone).isEqualTo(StatusTone.ON_TIME)

    @Test fun `late arrival only is its own flag`() {
        val s = StatusSummaries.of(live(arrEst = 25))
        assertThat(s.tone).isEqualTo(StatusTone.ARRIVING_LATE)
        assertThat(s.label).isEqualTo("Lands 25m late")
    }

    @Test fun `small arrival slip stays on time`() = assertThat(StatusSummaries.of(live(arrEst = 10)).tone).isEqualTo(StatusTone.ON_TIME)

    @Test fun `departure delay is a delay`() {
        val s = StatusSummaries.of(live(depEst = 35, arrEst = 35))
        assertThat(s.tone).isEqualTo(StatusTone.MINOR_DELAY)
        assertThat(s.label).isEqualTo("Delayed 35m")
    }
}
