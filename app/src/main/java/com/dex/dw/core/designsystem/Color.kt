package com.dex.dw.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class DexSemanticColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val chartPrimary: Color,
    val chartSecondary: Color,
    val chartTrack: Color,
    val hairline: Color
)

/**
 * Cool neutral surfaces with a single confident ultramarine accent.
 * Hierarchy comes from tonal layering and type weight, not borders or gradients.
 */
val DexLightColorScheme = lightColorScheme(
    primary = Color(0xFF2C4EDB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E9FC),
    onPrimaryContainer = Color(0xFF0F1E6B),
    secondary = Color(0xFF475467),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEF0F4),
    onSecondaryContainer = Color(0xFF1D2433),
    tertiary = Color(0xFF3B4A63),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE6EBF3),
    onTertiaryContainer = Color(0xFF1B2638),
    background = Color(0xFFF3F4F7),
    onBackground = Color(0xFF101828),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101828),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF5B6577),
    outline = Color(0xFFCBD0D9),
    outlineVariant = Color(0xFFE4E7EC),
    error = Color(0xFFD92D20),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A)
)

val DexDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8FA6FF),
    onPrimary = Color(0xFF0B1A66),
    primaryContainer = Color(0xFF1E2E85),
    onPrimaryContainer = Color(0xFFDDE4FF),
    secondary = Color(0xFF9AA3B2),
    onSecondary = Color(0xFF151A22),
    secondaryContainer = Color(0xFF232933),
    onSecondaryContainer = Color(0xFFE2E6EE),
    tertiary = Color(0xFF9DB0CC),
    onTertiary = Color(0xFF111B2B),
    tertiaryContainer = Color(0xFF222E40),
    onTertiaryContainer = Color(0xFFD8E3F2),
    background = Color(0xFF0C0E12),
    onBackground = Color(0xFFE7EAF0),
    surface = Color(0xFF14171C),
    onSurface = Color(0xFFE7EAF0),
    surfaceVariant = Color(0xFF1E222A),
    onSurfaceVariant = Color(0xFF9AA3B2),
    outline = Color(0xFF363C48),
    outlineVariant = Color(0xFF242933),
    error = Color(0xFFF97066),
    onError = Color(0xFF4A0F0A),
    errorContainer = Color(0xFF4A1A16),
    onErrorContainer = Color(0xFFFEE4E2)
)

val DexLightSemanticColors = DexSemanticColors(
    success = Color(0xFF12805C),
    successContainer = Color(0xFFDDF5EB),
    onSuccessContainer = Color(0xFF0A4A35),
    warning = Color(0xFFB54708),
    warningContainer = Color(0xFFFEF0C7),
    onWarningContainer = Color(0xFF6B2A05),
    danger = Color(0xFFD92D20),
    dangerContainer = Color(0xFFFEE4E2),
    onDangerContainer = Color(0xFF7A271A),
    info = Color(0xFF175CD3),
    infoContainer = Color(0xFFD9E9FF),
    onInfoContainer = Color(0xFF0B3A7E),
    chartPrimary = Color(0xFF2C4EDB),
    chartSecondary = Color(0xFF98A2B3),
    chartTrack = Color(0xFFE6E9F0),
    hairline = Color(0xFFEAECF0)
)

val DexDarkSemanticColors = DexSemanticColors(
    success = Color(0xFF47CD9C),
    successContainer = Color(0xFF123A2C),
    onSuccessContainer = Color(0xFFCDF4E5),
    warning = Color(0xFFFDB022),
    warningContainer = Color(0xFF3F2B0A),
    onWarningContainer = Color(0xFFFEE9B5),
    danger = Color(0xFFF97066),
    dangerContainer = Color(0xFF4A1A16),
    onDangerContainer = Color(0xFFFEE4E2),
    info = Color(0xFF84ADFF),
    infoContainer = Color(0xFF16284F),
    onInfoContainer = Color(0xFFD1E0FF),
    chartPrimary = Color(0xFF8FA6FF),
    chartSecondary = Color(0xFF667085),
    chartTrack = Color(0xFF232833),
    hairline = Color(0xFF21252E)
)

val LocalDexSemanticColors = staticCompositionLocalOf { DexLightSemanticColors }
