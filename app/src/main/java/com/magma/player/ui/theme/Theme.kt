package com.magma.player.ui.theme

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
val MagmaTextSecondary = Color(0xFFB8B8C2)
val MagmaTextTertiary = Color(0xFF6A6A73)
val MagmaOutline = Color(0xFF26262C)
val MagmaError = Color(0xFFFF5252)

private val MagmaColorScheme = darkColorScheme(
    primary = MagmaRed,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A1100),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = MagmaOrange,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF4A2300),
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
    outlineVariant = MagmaOutline,
    error = MagmaError,
    onError = Color.Black,
)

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
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.4.sp,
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
        content = content,
    )
}
