package com.magma.player.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/* ------------------------------------------------------------------ */
/* Palette — deep black + magma red / volcanic orange                  */
/* ------------------------------------------------------------------ */

val MagmaBlack = Color(0xFF000000)
val MagmaDeep = Color(0xFF050506)
val MagmaSurface = Color(0xFF0E0E11)
val MagmaSurfaceHigh = Color(0xFF17171B)
val MagmaRed = Color(0xFFFF3D00)
val MagmaOrange = Color(0xFFFF6D00)
val MagmaEmber = Color(0xFFFF9100)
val MagmaTextPrimary = Color(0xFFF4F4F6)
val MagmaTextSecondary = Color(0xFFD0D0D8)
val MagmaOutline = Color(0xFF8E8E9A)
/** Translucent dark plate that keeps text readable over the animated background. */
val MagmaPanel = Color(0xB3151118)
/** Empty part of sliders and progress lines. */
val MagmaTrack = Color(0x3DFFFFFF)
val MagmaError = Color(0xFFFF5252)

private val MagmaColorScheme = darkColorScheme(
    primary = MagmaRed,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A1100),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = MagmaOrange,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF6E3D1C),
    onSecondaryContainer = Color(0xFFFFDBC7),
    tertiary = MagmaEmber,
    background = MagmaDeep,
    onBackground = MagmaTextPrimary,
    surface = MagmaSurface,
    onSurface = MagmaTextPrimary,
    surfaceVariant = MagmaSurfaceHigh,
    onSurfaceVariant = MagmaTextSecondary,
    surfaceContainer = MagmaSurface,
    surfaceContainerHigh = MagmaSurfaceHigh,
    surfaceContainerHighest = Color(0xFF1E1E23),
    outline = MagmaOutline,
    outlineVariant = Color(0xFF45454E),
    error = MagmaError,
    onError = Color.Black,
)

// The background can be bright snow or dark sky: a soft shadow keeps text legible on both.
private val TextLift = Shadow(Color(0xA6000000), Offset(0f, 1f), blurRadius = 5f)

private val MagmaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 44.sp,
        letterSpacing = 2.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        letterSpacing = 0.5.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        shadow = TextLift,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        shadow = TextLift,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        shadow = TextLift,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        shadow = TextLift,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        shadow = TextLift,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        shadow = TextLift,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        shadow = TextLift,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.4.sp,
        shadow = Shadow.None, // button labels are dark on bright fills
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp,
    ),
)

/**
 * Magma Player theme. Dark mode is the only supported mode — the app is
 * designed around a deep black canvas with magma-red accents.
 */
@Composable
fun MagmaTheme(content: @Composable () -> Unit) {
    // Always dark: this is a dedicated music player, not a system-themed utility.
    MaterialTheme(
        colorScheme = MagmaColorScheme,
        typography = MagmaDesign.typography(LocalMagmaStyle.current, MagmaTypography),
    ) {
        // Without a Surface around the app, uncoloured text and icons would default to black.
        CompositionLocalProvider(LocalContentColor provides MagmaTextPrimary, content = content)
    }
}
