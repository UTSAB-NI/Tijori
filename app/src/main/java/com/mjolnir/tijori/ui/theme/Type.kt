package com.mjolnir.tijori.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Serif = FontFamily.Serif

private fun style(
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
    tracking: Double,
    family: FontFamily = FontFamily.Default,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
)

// Full Material 3 type scale on platform fonts (no bundled font): the system serif for display,
// headline and titleLarge gives the premium editorial feel; everything else stays on the sans.
val Typography = Typography(
    displayLarge = style(FontWeight.Medium, 57, 64, -0.25, Serif),
    displayMedium = style(FontWeight.Medium, 45, 52, 0.0, Serif),
    displaySmall = style(FontWeight.Medium, 36, 44, 0.0, Serif),
    headlineLarge = style(FontWeight.Medium, 32, 40, 0.0, Serif),
    headlineMedium = style(FontWeight.Medium, 28, 36, 0.0, Serif),
    headlineSmall = style(FontWeight.Medium, 24, 32, 0.0, Serif),
    titleLarge = style(FontWeight.Medium, 22, 28, 0.0, Serif),
    titleMedium = style(FontWeight.SemiBold, 16, 24, 0.15),
    titleSmall = style(FontWeight.Medium, 14, 20, 0.1),
    bodyLarge = style(FontWeight.Normal, 16, 24, 0.5),
    bodyMedium = style(FontWeight.Normal, 14, 20, 0.25),
    bodySmall = style(FontWeight.Normal, 12, 16, 0.4),
    labelLarge = style(FontWeight.Medium, 14, 20, 0.1),
    labelMedium = style(FontWeight.Medium, 12, 16, 0.8),
    labelSmall = style(FontWeight.Medium, 11, 16, 0.5),
)
