package com.yearzero.app.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Raw One Piece palette (Build.md section 3). Prefer MaterialTheme.colorScheme in UI code. */
object PirateColors {
    val Parchment = Color(0xFFF6EFDF)
    val ParchmentLow = Color(0xFFFFF9EC)
    val ParchmentHigh = Color(0xFFE8DCC3)
    val SeaGreen = Color(0xFF125A70)
    val SeaGreenDeep = Color(0xFF174659)
    val AntiqueGold = Color(0xFFBD9348)
    val StrawGold = Color(0xFFE8BD68)
    val Crimson = Color(0xFFB95543)
    val DeepSea = Color(0xFF0A1C2C)
    val Ink = Color(0xFF213343)
}

/** Parchment Light. */
val ParchmentLightColors = lightColorScheme(
    primary = PirateColors.SeaGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1E9E8),
    onPrimaryContainer = Color(0xFF103843),
    secondary = Color(0xFF805620),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E2BD),
    onSecondaryContainer = Color(0xFF3A2A08),
    tertiary = PirateColors.Crimson,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF6D8D1),
    onTertiaryContainer = Color(0xFF3E120A),
    error = PirateColors.Crimson,
    onError = Color.White,
    errorContainer = Color(0xFFF6D8D1),
    onErrorContainer = Color(0xFF3E120A),
    background = PirateColors.Parchment,
    onBackground = PirateColors.Ink,
    surface = PirateColors.Parchment,
    onSurface = PirateColors.Ink,
    surfaceVariant = PirateColors.ParchmentHigh,
    onSurfaceVariant = Color(0xFF4D483A),
    outline = Color(0xFF887E69),
    outlineVariant = Color(0xFFD4C4A6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PirateColors.ParchmentLow,
    surfaceContainer = Color(0xFFF1EFE4),
    surfaceContainerHigh = PirateColors.ParchmentHigh,
    surfaceContainerHighest = Color(0xFFE6E2CF)
)

/** Grand Line Night. */
val GrandLineNightColors = darkColorScheme(
    primary = Color(0xFFF2C477),
    onPrimary = Color(0xFF372404),
    primaryContainer = PirateColors.SeaGreenDeep,
    onPrimaryContainer = Color(0xFFDCF1EE),
    secondary = Color(0xFF8CE0D8),
    onSecondary = Color(0xFF073C3D),
    secondaryContainer = Color(0xFF21515E),
    onSecondaryContainer = Color(0xFFD4F3EE),
    tertiary = Color(0xFFF0A898),
    onTertiary = Color(0xFF5C1A0E),
    tertiaryContainer = Color(0xFF7E3426),
    onTertiaryContainer = Color(0xFFF6D8D1),
    error = Color(0xFFF0A898),
    onError = Color(0xFF5C1A0E),
    errorContainer = Color(0xFF7E3426),
    onErrorContainer = Color(0xFFF6D8D1),
    background = PirateColors.DeepSea,
    onBackground = Color(0xFFFFF3D9),
    surface = PirateColors.DeepSea,
    onSurface = Color(0xFFFFF3D9),
    surfaceVariant = Color(0xFF284454),
    onSurfaceVariant = Color(0xFFBCD1D3),
    outline = Color(0xFF7C9AA2),
    outlineVariant = Color(0xFF355164),
    surfaceContainerLowest = Color(0xFF071725),
    surfaceContainerLow = Color(0xFF112A3D),
    surfaceContainer = Color(0xFF163247),
    surfaceContainerHigh = Color(0xFF1A3C4D),
    surfaceContainerHighest = Color(0xFF24495A)
)
