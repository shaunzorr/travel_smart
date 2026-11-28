package dev.waypoint.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LocalWaypointColors = staticCompositionLocalOf { DarkWaypointColors }

/** Dark-first. Light follows the system when the user runs a light theme. */
@Composable
fun WaypointTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkWaypointColors else LightWaypointColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent,
            // Containers drive FABs, tonal buttons and selected chips; unset they fall back to
            // Material's default purple.
            primaryContainer = Color(0xFF1F3A6B), onPrimaryContainer = Color(0xFFD6E4FF),
            secondary = c.accent, onSecondary = c.onAccent,
            secondaryContainer = Color(0xFF223047), onSecondaryContainer = c.textPrimary,
            tertiary = c.inbound, onTertiary = c.onAccent,
            tertiaryContainer = Color(0xFF2E2550), onTertiaryContainer = Color(0xFFE5DEFF),
            inversePrimary = c.accent,
            background = c.background, onBackground = c.textPrimary,
            surface = c.surface, onSurface = c.textPrimary,
            surfaceVariant = c.surfaceRaised, onSurfaceVariant = c.textSecondary,
            surfaceContainer = c.surface, surfaceContainerHigh = c.surfaceRaised, surfaceContainerHighest = c.surfaceRaised,
            surfaceContainerLow = c.surface, surfaceContainerLowest = c.background,
            outline = c.outline, outlineVariant = c.outline,
            error = c.statusCancelled,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent,
            primaryContainer = Color(0xFFD6E4FF), onPrimaryContainer = Color(0xFF0B2A5C),
            secondary = c.accent, onSecondary = c.onAccent,
            secondaryContainer = Color(0xFFE3EAF5), onSecondaryContainer = c.textPrimary,
            tertiary = c.inbound, onTertiary = c.onAccent,
            tertiaryContainer = Color(0xFFE5DEFF), onTertiaryContainer = Color(0xFF2E2550),
            background = c.background, onBackground = c.textPrimary,
            surface = c.surface, onSurface = c.textPrimary,
            surfaceVariant = c.surfaceRaised, onSurfaceVariant = c.textSecondary,
            outline = c.outline, outlineVariant = c.outline,
            error = c.statusCancelled,
        )
    }
    CompositionLocalProvider(LocalWaypointColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = WaypointTypography,
            shapes = Shapes(
                small = RoundedCornerShape(Radii.sm),
                medium = RoundedCornerShape(Radii.md),
                large = RoundedCornerShape(Radii.lg),
            ),
            content = content,
        )
    }
}

object WaypointTheme {
    val colors: WaypointColors
        @Composable @ReadOnlyComposable get() = LocalWaypointColors.current
}
