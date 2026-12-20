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
 * Restrained neutral palette with a single muted sage-slate accent.
 * Designed for calm readability like mature commercial Android tools.
 */
val DexLightColorScheme = lightColorScheme(
    primary = Color(0xFF1F5C58),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3EFED),
    onPrimaryContainer = Color(0xFF103734),
    secondary = Color(0xFF4B5563),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECEEF1),
    onSecondaryContainer = Color(0xFF1F2937),
    tertiary = Color(0xFF3F4E63),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE8EDF3),
    onTertiaryContainer = Color(0xFF1E293B),
    background = Color(0xFFF6F6F4),
    onBackground = Color(0xFF16181A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16181A),
    surfaceVariant = Color(0xFFEFEEEC),
    onSurfaceVariant = Color(0xFF5C626B),
    outline = Color(0xFFD0D4D9),
    outlineVariant = Color(0xFFE6E7E9),
    error = Color(0xFFA93333),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF8E6E6),
    onErrorContainer = Color(0xFF5F1A1A)
)

val DexDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CC0BA),
    onPrimary = Color(0xFF0A2927),
    primaryContainer = Color(0xFF193C39),
    onPrimaryContainer = Color(0xFFCDE7E4),
    secondary = Color(0xFF9AA3AD),
    onSecondary = Color(0xFF181A1D),
    secondaryContainer = Color(0xFF23262B),
    onSecondaryContainer = Color(0xFFE2E5E9),
    tertiary = Color(0xFF9CB0C9),
    onTertiary = Color(0xFF141E2B),
    tertiaryContainer = Color(0xFF232F3F),
    onTertiaryContainer = Color(0xFFD8E3F0),
    background = Color(0xFF101214),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF181A1E),
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF212429),
    onSurfaceVariant = Color(0xFF949BA4),
    outline = Color(0xFF343941),
    outlineVariant = Color(0xFF262A30),
    error = Color(0xFFE27C7C),
    onError = Color(0xFF3E1111),
    errorContainer = Color(0xFF421C1C),
    onErrorContainer = Color(0xFFF8D6D6)
)

val DexLightSemanticColors = DexSemanticColors(
    success = Color(0xFF246A44),
    successContainer = Color(0xFFE5F2EB),
    onSuccessContainer = Color(0xFF16432B),
    warning = Color(0xFF8C5B12),
    warningContainer = Color(0xFFF7EFE0),
    onWarningContainer = Color(0xFF5A3908),
    danger = Color(0xFFA93333),
    dangerContainer = Color(0xFFF8E6E6),
    onDangerContainer = Color(0xFF5F1A1A),
    info = Color(0xFF335B7D),
    infoContainer = Color(0xFFE6EEF5),
    onInfoContainer = Color(0xFF1B354B),
    chartPrimary = Color(0xFF1F5C58),
    chartSecondary = Color(0xFF6B7280),
    chartTrack = Color(0xFFE8E9EB),
    hairline = Color(0xFFE6E7E9)
)

val DexDarkSemanticColors = DexSemanticColors(
    success = Color(0xFF6DC090),
    successContainer = Color(0xFF183625),
    onSuccessContainer = Color(0xFFCDEBD8),
    warning = Color(0xFFD6A85E),
    warningContainer = Color(0xFF3A2C16),
    onWarningContainer = Color(0xFFF5DFB8),
    danger = Color(0xFFE27C7C),
    dangerContainer = Color(0xFF421C1C),
    onDangerContainer = Color(0xFFF8D6D6),
    info = Color(0xFF84B2DA),
    infoContainer = Color(0xFF1C2F40),
    onInfoContainer = Color(0xFFD2E4F4),
    chartPrimary = Color(0xFF7CC0BA),
    chartSecondary = Color(0xFF6B7280),
    chartTrack = Color(0xFF262A30),
    hairline = Color(0xFF262A30)
)

val LocalDexSemanticColors = staticCompositionLocalOf { DexLightSemanticColors }
