package com.magma.player.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
internal data class LiquidGlass(
    val opacity: Float = .33f,
    val frost: Float = .23f,
    val bend: Float = .81f,
    val ember: Float = .72f,
)

internal val LocalLiquidGlass = staticCompositionLocalOf { LiquidGlass() }

