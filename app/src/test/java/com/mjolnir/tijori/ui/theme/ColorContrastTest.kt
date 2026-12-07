package com.mjolnir.tijori.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastTest {

    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double {
        val argb = color.toArgb()
        return 0.2126 * channel((argb shr 16) and 0xFF) +
            0.7152 * channel((argb shr 8) and 0xFF) +
            0.0722 * channel(argb and 0xFF)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun pairs(s: ColorScheme): List<Triple<String, Color, Color>> = listOf(
        Triple("primary/onPrimary", s.primary, s.onPrimary),
        Triple("primaryContainer/onPrimaryContainer", s.primaryContainer, s.onPrimaryContainer),
        Triple("secondary/onSecondary", s.secondary, s.onSecondary),
        Triple("secondaryContainer/onSecondaryContainer", s.secondaryContainer, s.onSecondaryContainer),
        Triple("tertiary/onTertiary", s.tertiary, s.onTertiary),
        Triple("tertiaryContainer/onTertiaryContainer", s.tertiaryContainer, s.onTertiaryContainer),
        Triple("error/onError", s.error, s.onError),
        Triple("errorContainer/onErrorContainer", s.errorContainer, s.onErrorContainer),
        Triple("surface/onSurface", s.surface, s.onSurface),
        Triple("surfaceVariant/onSurfaceVariant", s.surfaceVariant, s.onSurfaceVariant),
        Triple("background/onBackground", s.background, s.onBackground),
        Triple("inverseSurface/inverseOnSurface", s.inverseSurface, s.inverseOnSurface),
    )

    private fun check(name: String, scheme: ColorScheme) {
        val failures = pairs(scheme).mapNotNull { (label, bg, fg) ->
            val ratio = contrast(bg, fg)
            if (ratio < 4.5) "$name $label = %.2f (< 4.5)".format(ratio) else null
        }.toMutableList()
        val outline = contrast(scheme.surface, scheme.outline)
        if (outline < 3.0) failures += "$name outline/surface = %.2f (< 3.0)".format(outline)
        assertTrue(failures.joinToString("; "), failures.isEmpty())
    }

    @Test
    fun lightSchemeMeetsAa() = check("light", TijoriLightColors)

    @Test
    fun darkSchemeMeetsAa() = check("dark", TijoriDarkColors)

    @Test
    fun everyAccentInEveryModeMeetsAa() {
        for (accent in Accent.entries) {
            check("$accent light", tijoriColorScheme(accent, dark = false))
            check("$accent dark", tijoriColorScheme(accent, dark = true))
            check("$accent black", tijoriColorScheme(accent, dark = true, black = true))
        }
    }
}
