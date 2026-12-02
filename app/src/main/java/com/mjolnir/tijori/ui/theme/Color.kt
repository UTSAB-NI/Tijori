package com.mjolnir.tijori.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Luxe vault palette: warm charcoal + champagne gold (dark), ivory + bronze gold (light),
// with platinum and muted teal as supporting hues. ColorContrastTest enforces WCAG AA.

internal val TijoriLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF7A5A12),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF4E3B8),
    onPrimaryContainer = Color(0xFF2B1E00),
    inversePrimary = Color(0xFFE3C27D),
    secondary = Color(0xFF4A4D57),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E5EA),
    onSecondaryContainer = Color(0xFF1B1C21),
    tertiary = Color(0xFF2F6B66),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEBE7),
    onTertiaryContainer = Color(0xFF00201E),
    background = Color(0xFFFAF7F0),
    onBackground = Color(0xFF1C1B18),
    surface = Color(0xFFFAF7F0),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFE8E3D8),
    onSurfaceVariant = Color(0xFF4A473F),
    surfaceTint = Color(0xFF7A5A12),
    inverseSurface = Color(0xFF2F2E2A),
    inverseOnSurface = Color(0xFFF4F0E8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF7A766C),
    outlineVariant = Color(0xFFD1CBBD),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFAF7F0),
    surfaceDim = Color(0xFFDDD8CC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F1E8),
    surfaceContainer = Color(0xFFEFEAE0),
    surfaceContainerHigh = Color(0xFFE9E3D7),
    surfaceContainerHighest = Color(0xFFE3DDD0),
)

internal val TijoriDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFE3C27D),
    onPrimary = Color(0xFF3A2A00),
    primaryContainer = Color(0xFF3B2F14),
    onPrimaryContainer = Color(0xFFF6DFA8),
    inversePrimary = Color(0xFF7A5A12),
    secondary = Color(0xFFC5C7D0),
    onSecondary = Color(0xFF2A2C33),
    secondaryContainer = Color(0xFF2E3038),
    onSecondaryContainer = Color(0xFFE3E4EA),
    tertiary = Color(0xFF8FC9C4),
    onTertiary = Color(0xFF00302D),
    tertiaryContainer = Color(0xFF1E4A47),
    onTertiaryContainer = Color(0xFFBFEFEA),
    background = Color(0xFF0B0C0F),
    onBackground = Color(0xFFE8E6E1),
    surface = Color(0xFF0B0C0F),
    onSurface = Color(0xFFE8E6E1),
    surfaceVariant = Color(0xFF2A2B31),
    onSurfaceVariant = Color(0xFFB5B3AD),
    surfaceTint = Color(0xFFE3C27D),
    inverseSurface = Color(0xFFE8E6E1),
    inverseOnSurface = Color(0xFF2B2A27),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8A8882),
    outlineVariant = Color(0xFF2F3036),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2A2C33),
    surfaceDim = Color(0xFF0B0C0F),
    surfaceContainerLowest = Color(0xFF07080A),
    surfaceContainerLow = Color(0xFF121317),
    surfaceContainer = Color(0xFF17181D),
    surfaceContainerHigh = Color(0xFF1E2026),
    surfaceContainerHighest = Color(0xFF262830),
)

/** Accent colour roles for one brightness. */
private class AccentRoles(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
)

private fun accentRoles(accent: Accent, dark: Boolean): AccentRoles = when (accent) {
    Accent.Gold -> if (dark) {
        AccentRoles(Color(0xFFE3C27D), Color(0xFF3A2A00), Color(0xFF3B2F14), Color(0xFFF6DFA8))
    } else {
        AccentRoles(Color(0xFF7A5A12), Color(0xFFFFFFFF), Color(0xFFF4E3B8), Color(0xFF2B1E00))
    }
    Accent.Teal -> if (dark) {
        AccentRoles(Color(0xFF7FD4C8), Color(0xFF00382F), Color(0xFF123F3A), Color(0xFFBFEDE6))
    } else {
        AccentRoles(Color(0xFF0E6B63), Color(0xFFFFFFFF), Color(0xFFBFEDE6), Color(0xFF00201C))
    }
    Accent.Rose -> if (dark) {
        AccentRoles(Color(0xFFFFB0C2), Color(0xFF5E1130), Color(0xFF481E2D), Color(0xFFFFD9E0))
    } else {
        AccentRoles(Color(0xFFA33A55), Color(0xFFFFFFFF), Color(0xFFFFD9E0), Color(0xFF3F0017))
    }
    Accent.Blue -> if (dark) {
        AccentRoles(Color(0xFFAAC7FF), Color(0xFF0A305F), Color(0xFF1C3358), Color(0xFFD7E3FF))
    } else {
        AccentRoles(Color(0xFF2F5FA7), Color(0xFFFFFFFF), Color(0xFFD7E3FF), Color(0xFF001B3E))
    }
    Accent.Green -> if (dark) {
        AccentRoles(Color(0xFF9CD6A3), Color(0xFF00391A), Color(0xFF1B3D26), Color(0xFFB8F2BE))
    } else {
        AccentRoles(Color(0xFF2E6B3A), Color(0xFFFFFFFF), Color(0xFFB8F2BE), Color(0xFF00210B))
    }
    Accent.Violet -> if (dark) {
        AccentRoles(Color(0xFFD0BCFF), Color(0xFF381E72), Color(0xFF3A2F5C), Color(0xFFE8DDFF))
    } else {
        AccentRoles(Color(0xFF6A4FA3), Color(0xFFFFFFFF), Color(0xFFE8DDFF), Color(0xFF22005D))
    }
}

/**
 * The colour scheme for an [accent] in light, dark, or true-black ([black], which implies dark) form. Only the
 * primary family changes with the accent; neutrals stay, and the true-black variant swaps the dark neutrals for black.
 */
internal fun tijoriColorScheme(accent: Accent, dark: Boolean, black: Boolean = false): ColorScheme {
    val useDark = dark || black
    val base = if (useDark) TijoriDarkColors else TijoriLightColors
    val a = accentRoles(accent, useDark)
    val themed = base.copy(
        primary = a.primary,
        onPrimary = a.onPrimary,
        primaryContainer = a.container,
        onPrimaryContainer = a.onContainer,
        surfaceTint = a.primary,
        inversePrimary = accentRoles(accent, !useDark).primary,
    )
    return if (black) {
        themed.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceDim = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0B0B0D),
            surfaceContainer = Color(0xFF111114),
            surfaceContainerHigh = Color(0xFF18181C),
            surfaceContainerHighest = Color(0xFF202026),
            outlineVariant = Color(0xFF2A2A30),
        )
    } else {
        themed
    }
}

/** The colour shown for [accent] in pickers. */
internal fun accentSwatch(accent: Accent): Color = accentRoles(accent, dark = false).primary
