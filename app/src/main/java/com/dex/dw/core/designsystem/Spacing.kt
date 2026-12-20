package com.dex.dw.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class DexSpacingTokens(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val cardRadius: Dp = 10.dp,
    val chipRadius: Dp = 6.dp,
    val borderWidth: Dp = 1.dp
)

val LocalDexSpacing = staticCompositionLocalOf { DexSpacingTokens() }
