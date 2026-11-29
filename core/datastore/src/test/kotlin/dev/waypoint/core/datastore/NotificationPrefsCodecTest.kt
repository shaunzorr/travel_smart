package dev.waypoint.core.datastore

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings
import org.junit.Test

class NotificationPrefsCodecTest {
    private val none = NotificationPrefsCodec.Legacy(null, null, null, null)

    @Test fun `fresh install has everything on`() {
        assertThat(NotificationPrefsCodec.decode(null, none).disabled).isEmpty()
    }

    @Test fun `earlier reminder switches that were off stay off`() {
        val d = NotificationPrefsCodec.decode(null, NotificationPrefsCodec.Legacy(checkIn = false, leave = true, boarding = null, passport = false))
        assertThat(d.disabled).containsExactly(NotificationKind.CHECK_IN_OPENS, NotificationKind.PASSPORT)
    }

    @Test fun `round trips and ignores names from other versions`() {
        val n = NotificationSettings(setOf(NotificationKind.DEPARTED, NotificationKind.STAY_CHECK_OUT))
        assertThat(NotificationPrefsCodec.decode(NotificationPrefsCodec.encode(n) + "SOMETHING_REMOVED", none)).isEqualTo(n)
    }
}
