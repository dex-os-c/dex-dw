package com.dex.dw.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Composable
fun DexTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DexDarkColorScheme else DexLightColorScheme
    val semanticColors = if (darkTheme) DexDarkSemanticColors else DexLightSemanticColors

    CompositionLocalProvider(
        LocalDexSemanticColors provides semanticColors,
        LocalDexSpacing provides DexSpacingTokens()
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DexTypography,
            content = content
        )
    }
}

object DexTheme {
    val semantic: DexSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalDexSemanticColors.current

    val spacing: DexSpacingTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalDexSpacing.current
}
