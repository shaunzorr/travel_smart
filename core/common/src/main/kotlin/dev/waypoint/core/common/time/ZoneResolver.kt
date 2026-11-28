package dev.waypoint.core.common.time

import java.time.ZoneId

/**
 * Resolves IANA zone IDs, tolerating devices whose tzdata predates recent renames.
 * The bundled airport data uses current names; older Android builds may only know the legacy ones.
 */
object ZoneResolver {
    private val legacyAliases = mapOf(
        "Europe/Kyiv" to "Europe/Kiev",
        "America/Nuuk" to "America/Godthab",
        "America/Ciudad_Juarez" to "America/Denver",
        "Asia/Qostanay" to "Asia/Almaty",
        "Pacific/Kanton" to "Pacific/Enderbury",
        "Asia/Yangon" to "Asia/Rangoon",
        "Asia/Kolkata" to "Asia/Calcutta",
        "Asia/Kathmandu" to "Asia/Katmandu",
        "Asia/Ho_Chi_Minh" to "Asia/Saigon",
    )

    fun resolve(id: String?): ZoneId? {
        if (id.isNullOrBlank()) return null
        return runCatching { ZoneId.of(id) }.getOrNull()
            ?: legacyAliases[id]?.let { runCatching { ZoneId.of(it) }.getOrNull() }
    }

    fun resolveOrUtc(id: String?): ZoneId = resolve(id) ?: ZoneId.of("UTC")
}
