package dev.waypoint.core.datastore

import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings

/**
 * Stored form of [NotificationSettings]: the names of switched-off kinds. Unknown names (a kind
 * removed in a later version) are dropped; the four pre-manager reminder switches still count
 * when they were turned off, so nobody's earlier choice is lost.
 */
internal object NotificationPrefsCodec {
    data class Legacy(val checkIn: Boolean?, val leave: Boolean?, val boarding: Boolean?, val passport: Boolean?)

    fun decode(stored: Set<String>?, legacy: Legacy): NotificationSettings {
        val off = stored.orEmpty().mapNotNull { n -> NotificationKind.entries.firstOrNull { it.name == n } }.toSet()
        val legacyOff = listOfNotNull(
            NotificationKind.CHECK_IN_OPENS.takeIf { legacy.checkIn == false },
            NotificationKind.LEAVE_FOR_AIRPORT.takeIf { legacy.leave == false },
            NotificationKind.BOARDING_SOON.takeIf { legacy.boarding == false },
            NotificationKind.PASSPORT.takeIf { legacy.passport == false },
        )
        return NotificationSettings(off + legacyOff)
    }

    fun encode(n: NotificationSettings): Set<String> = n.disabled.map { it.name }.toSet()
}
