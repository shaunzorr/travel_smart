package dev.waypoint.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Raw palette. Screens never use these directly — go through [WaypointColors]. */
internal object Palette {
    val Ink950 = Color(0xFF07090C)
    val Ink900 = Color(0xFF0C0F13)
    val Ink850 = Color(0xFF12161B)
    val Ink800 = Color(0xFF181D24)
    val Ink700 = Color(0xFF232A33)
    val Ink600 = Color(0xFF323B47)
    val Ink400 = Color(0xFF6B7684)
    val Ink300 = Color(0xFF97A2B0)
    val Ink100 = Color(0xFFE6EAF0)
    val Paper = Color(0xFFF6F7F9)
    val PaperDim = Color(0xFFE9ECF1)

    val Sky = Color(0xFF6AA8FF)
    val SkyDeep = Color(0xFF2F6FD6)
    val Mint = Color(0xFF39D98A)
    val Amber = Color(0xFFF7B940)
    val Ember = Color(0xFFFF7A45)
    val Crimson = Color(0xFFFF4D5E)
    val Violet = Color(0xFFA78BFA)
}

/** Semantic tokens, including flight-status colours M3 has no slot for. */
@Immutable
data class WaypointColors(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val outline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val statusOnTime: Color,
    /** Departs on time, lands late: distinct from delays so it does not read as leave later. */
    val statusArrivingLate: Color,
    val statusMinorDelay: Color,
    val statusMajorDelay: Color,
    val statusCancelled: Color,
    val statusInAir: Color,
    val statusNeutral: Color,
    val inbound: Color,
)

internal val DarkWaypointColors = WaypointColors(
    background = Palette.Ink900,
    surface = Palette.Ink850,
    surfaceRaised = Palette.Ink800,
    outline = Palette.Ink700,
    textPrimary = Palette.Ink100,
    textSecondary = Palette.Ink300,
    textTertiary = Palette.Ink400,
    accent = Palette.Sky,
    onAccent = Palette.Ink950,
    statusOnTime = Palette.Mint,
    statusArrivingLate = Color(0xFF5EC8E5),
    statusMinorDelay = Palette.Amber,
    statusMajorDelay = Palette.Ember,
    statusCancelled = Palette.Crimson,
    statusInAir = Palette.Sky,
    statusNeutral = Palette.Ink300,
    inbound = Palette.Violet,
)

internal val LightWaypointColors = WaypointColors(
    background = Palette.Paper,
    surface = Color.White,
    surfaceRaised = Palette.PaperDim,
    outline = Color(0xFFD5DAE1),
    textPrimary = Palette.Ink900,
    textSecondary = Palette.Ink600,
    textTertiary = Palette.Ink400,
    accent = Palette.SkyDeep,
    onAccent = Color.White,
    statusOnTime = Color(0xFF138A55),
    statusArrivingLate = Color(0xFF0B7A99),
    statusMinorDelay = Color(0xFFB57900),
    statusMajorDelay = Color(0xFFC94A14),
    statusCancelled = Color(0xFFC4162A),
    statusInAir = Palette.SkyDeep,
    statusNeutral = Palette.Ink600,
    inbound = Color(0xFF6D4AD8),
)

/** 4-pt spacing scale and shape radii. */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screenGutter = 16.dp
}

object Radii {
    val sm = 8.dp
    val md = 14.dp
    val lg = 20.dp
    val pill = 999.dp
}
