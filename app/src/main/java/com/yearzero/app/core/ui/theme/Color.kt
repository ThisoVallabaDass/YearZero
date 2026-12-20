package com.yearzero.app.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Raw One Piece palette (Build.md section 3). Prefer MaterialTheme.colorScheme in UI code. */
object PirateColors {
    val Parchment = Color(0xFFFAF9F5)
    val ParchmentLow = Color(0xFFF6F5EE)
    val ParchmentHigh = Color(0xFFEDEADA)
    val SeaGreen = Color(0xFF205548)
    val SeaGreenDeep = Color(0xFF174C43)
    val AntiqueGold = Color(0xFFBD9348)
    val StrawGold = Color(0xFFE8BD68)
    val Crimson = Color(0xFFB95543)
    val DeepSea = Color(0xFF0E1A1F)
    val Ink = Color(0xFF1F1C15)
}

/** Parchment Light. */
val ParchmentLightColors = lightColorScheme(
    primary = PirateColors.SeaGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE5DC),
    onPrimaryContainer = Color(0xFF0B2B24),
    secondary = PirateColors.AntiqueGold,
    onSecondary = Color(0xFF2A1E05),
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
    outline = Color(0xFF8A836E),
    outlineVariant = Color(0xFFD8D3BF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PirateColors.ParchmentLow,
    surfaceContainer = Color(0xFFF1EFE4),
    surfaceContainerHigh = PirateColors.ParchmentHigh,
    surfaceContainerHighest = Color(0xFFE6E2CF)
)

/** Grand Line Night. */
val GrandLineNightColors = darkColorScheme(
    primary = Color(0xFF8FCDB9),
    onPrimary = Color(0xFF00382D),
    primaryContainer = PirateColors.SeaGreenDeep,
    onPrimaryContainer = Color(0xFFCFE5DC),
    secondary = PirateColors.StrawGold,
    onSecondary = Color(0xFF3F2C00),
    secondaryContainer = Color(0xFF5A4318),
    onSecondaryContainer = Color(0xFFF3E2BD),
    tertiary = Color(0xFFF0A898),
    onTertiary = Color(0xFF5C1A0E),
    tertiaryContainer = Color(0xFF7E3426),
    onTertiaryContainer = Color(0xFFF6D8D1),
    error = Color(0xFFF0A898),
    onError = Color(0xFF5C1A0E),
    errorContainer = Color(0xFF7E3426),
    onErrorContainer = Color(0xFFF6D8D1),
    background = PirateColors.DeepSea,
    onBackground = Color(0xFFE9E4D4),
    surface = PirateColors.DeepSea,
    onSurface = Color(0xFFE9E4D4),
    surfaceVariant = Color(0xFF2A3A3A),
    onSurfaceVariant = Color(0xFFC2C8BE),
    outline = Color(0xFF8C9690),
    outlineVariant = Color(0xFF3F4B48),
    surfaceContainerLowest = Color(0xFF09141A),
    surfaceContainerLow = Color(0xFF13232A),
    surfaceContainer = Color(0xFF172930),
    surfaceContainerHigh = Color(0xFF1E3238),
    surfaceContainerHighest = Color(0xFF263B41)
)
