package dev.waypoint.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Installed version, read from the package so it always matches the APK (CI sets versionCode = build number). */
internal data class InstalledVersion(val name: String, val build: Long, val debug: Boolean, val installedAt: Instant)

internal fun installedVersion(context: Context): InstalledVersion? = runCatching {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
    }
    InstalledVersion(
        name = info.versionName ?: "?",
        build = info.longVersionCode,
        debug = context.packageName.endsWith(".debug"),
        installedAt = Instant.ofEpochMilli(info.lastUpdateTime),
    )
}.getOrNull()

@Composable
internal fun VersionFooter(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val v = remember { installedVersion(context) } ?: return
    val installed = remember(v) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withZone(ZoneId.systemDefault()).format(v.installedAt)
    }
    Column(modifier.fillMaxWidth().padding(bottom = Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Waypoint ${v.name}${if (v.debug) " (debug)" else ""} · build ${v.build}",
            style = MaterialTheme.typography.labelMedium,
            color = WaypointTheme.colors.textSecondary,
        )
        Text(
            "Installed $installed",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textTertiary,
        )
    }
}
