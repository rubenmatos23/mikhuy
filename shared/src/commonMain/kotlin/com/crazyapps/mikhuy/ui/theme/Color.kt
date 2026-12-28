package com.crazyapps.mikhuy.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Palette "Andean Fiesta" (docs/design/README.md). Dark theme only. */
object MikhuyColors {
    val background = Color(0xFF17112B)
    val surface = Color(0xFF1E1738)
    val surfaceRaised = Color(0xFF221A3D)
    val surfaceItem = Color(0xFF261E45)
    val border = Color(0xFF2C2350)
    val borderStrong = Color(0xFF3A3063)
    val outline = Color(0xFF7B6FB5)

    val textPrimary = Color(0xFFF6F1FF)
    val textBody = Color(0xFFE4DDF7)
    val textMuted = Color(0xFFB4A9D6)

    val saffron = Color(0xFFFFB627)
    val saffronPressedEdge = Color(0xFFC7841A)
    val magenta = Color(0xFFFF4F79)
    val teal = Color(0xFF2EC4B6)
    val onPrimary = Color(0xFF17112B)

    // Values used in the mockups that are not named in the README palette table.
    /** Icon buttons in the bars and panels (settings, close, stepper). */
    val iconButton = Color(0xFFD9D1F2)
    /** Image placeholders: fill, dashed border, icon. */
    val placeholderFill = Color(0xFF31285A)
    val placeholderBorder = Color(0xFF4B4080)
    val placeholderIcon = Color(0xFF8E83C2)
    /** Background of the "✓ score" pill: teal at 14 %. */
    val tealSoft = Color(0x242EC4B6)

    /** rgba(255, 182, 39, 0.14): streak pill. */
    val saffronSoft = Color(0x24FFB627)
    /** Streak pill without a streak: textMuted at 14 %. */
    val mutedSoft = Color(0x24B4A9D6)
    /** Legend background: surface at 92 %. */
    val legendBackground = Color(0xEB1E1738)

    // Country states on the map.
    val countryLocked = surfaceItem
    val countryNotStartedOutline = outline
    val countryInProgress = teal
    val countryConquered = saffron
    val countrySelectedOutline = magenta
    /** Borders between filled countries. */
    val countryBorder = background
}

internal val MikhuyColorScheme = darkColorScheme(
    primary = MikhuyColors.saffron,
    onPrimary = MikhuyColors.onPrimary,
    primaryContainer = MikhuyColors.saffronPressedEdge,
    onPrimaryContainer = MikhuyColors.onPrimary,
    secondary = MikhuyColors.teal,
    onSecondary = MikhuyColors.onPrimary,
    tertiary = MikhuyColors.magenta,
    onTertiary = MikhuyColors.onPrimary,
    background = MikhuyColors.background,
    onBackground = MikhuyColors.textPrimary,
    surface = MikhuyColors.surface,
    onSurface = MikhuyColors.textPrimary,
    surfaceVariant = MikhuyColors.surfaceItem,
    onSurfaceVariant = MikhuyColors.textMuted,
    surfaceContainerLowest = MikhuyColors.background,
    surfaceContainerLow = MikhuyColors.surface,
    surfaceContainer = MikhuyColors.surface,
    surfaceContainerHigh = MikhuyColors.surfaceRaised,
    surfaceContainerHighest = MikhuyColors.surfaceItem,
    outline = MikhuyColors.borderStrong,
    outlineVariant = MikhuyColors.border,
    inverseSurface = MikhuyColors.textPrimary,
    inverseOnSurface = MikhuyColors.background,
    scrim = Color.Black,
)
