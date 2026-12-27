package com.magma.player.ui.theme

import android.content.Context
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.magma.player.ui.components.PlayerMode

enum class MagmaStyle { LIQUID_GLASS, MODERNISM }

internal class AppearancePreferences(context: Context) {
    private val preferences = context.getSharedPreferences("magma-appearance", Context.MODE_PRIVATE)

    fun read(): MagmaStyle = MagmaStyle.entries.firstOrNull {
        it.name == preferences.getString("style", null)
    } ?: MagmaStyle.LIQUID_GLASS

    fun readPlayerMode(): PlayerMode? = PlayerMode.read(preferences.getString("player_mode", null))

    fun savePlayerMode(mode: PlayerMode) {
        preferences.edit().putString("player_mode", mode.name).apply()
    }

    fun readHaptics(): Boolean = preferences.getBoolean("haptics", true)

    fun saveHaptics(enabled: Boolean) {
        preferences.edit().putBoolean("haptics", enabled).apply()
    }

    fun readGlass(): LiquidGlass {
        val defaults = LiquidGlass()
        return LiquidGlass(
            opacity = preferences.getFloat("glass_opacity", defaults.opacity).coerceIn(0f, 1f),
            frost = preferences.getFloat("glass_frost", defaults.frost).coerceIn(0f, 1f),
            bend = preferences.getFloat("glass_bend", defaults.bend).coerceIn(0f, 1f),
            ember = preferences.getFloat("glass_ember", defaults.ember).coerceIn(0f, 1f),
        )
    }

    fun saveGlass(glass: LiquidGlass) {
        preferences.edit().putFloat("glass_opacity", glass.opacity).putFloat("glass_frost", glass.frost)
            .putFloat("glass_bend", glass.bend).putFloat("glass_ember", glass.ember).apply()
    }

    fun save(style: MagmaStyle) {
        preferences.edit().putString("style", style.name).apply()
    }
}

internal val LocalMagmaStyle = staticCompositionLocalOf { MagmaStyle.LIQUID_GLASS }

@Immutable
internal data class MagmaSurfaceTokens(
    val plane: Color,
    val frosted: Color,
    val rim: Color,
    val shadow: Color,
    val selected: Color,
)

internal object MagmaDesign {
    val ScreenMargin = 20.dp
    val SectionGap = 28.dp
    val CardGap = 12.dp
    val DockInset = 12.dp
    val TouchTarget = 48.dp
    val Basalt = Color(0xFF17171A)
    val Glass = Color(0xB816131A)
    val GlassFallback = Color(0xED1F1A21)
    val GlassRim = Color(0x70F4C4AA)
    val BasaltRim = Color(0xFF424147)
    val InnerShadow = Color(0xA0000000)
    val ActivePlane = Color(0xFF432319)
    val FrostedActive = Color(0x664F2A20)
    val ArtworkShades = listOf(
        Color(0xFF8F422E), Color(0xFF5C627B), Color(0xFF995B26),
        Color(0xFF754B67), Color(0xFF476A6C), Color(0xFF875745),
    )
    val ArtworkDark = Color(0xFF100D14)
    val WaveformUnplayed = Color(0xFFA5A4B0)

    fun surfaces(style: MagmaStyle): MagmaSurfaceTokens = when (style) {
        MagmaStyle.LIQUID_GLASS -> MagmaSurfaceTokens(GlassFallback, Glass, GlassRim, InnerShadow, FrostedActive)
        MagmaStyle.MODERNISM -> MagmaSurfaceTokens(Basalt, Basalt, BasaltRim, Color.Transparent, ActivePlane)
    }

    fun shape(style: MagmaStyle, large: Boolean = false) = RoundedCornerShape(
        when (style) {
            MagmaStyle.LIQUID_GLASS -> if (large) 28.dp else 16.dp
            MagmaStyle.MODERNISM -> if (large) 8.dp else 4.dp
        }
    )

    fun nestedShape(style: MagmaStyle, inset: androidx.compose.ui.unit.Dp) =
        RoundedCornerShape(((if (style == MagmaStyle.LIQUID_GLASS) 28.dp else 8.dp) - inset).coerceAtLeast(0.dp))

    fun typography(style: MagmaStyle, base: androidx.compose.material3.Typography) = base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = FontFamily.Monospace),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = if (style == MagmaStyle.MODERNISM) androidx.compose.ui.text.font.FontWeight.Black
                else base.headlineLarge.fontWeight,
        ),
    )
}

internal fun TextStyle.tabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")

internal object MagmaMotionTokens {
    val Press = spring<Float>(dampingRatio = .75f, stiffness = 900f)
    val PrecisePress = spring<Float>(dampingRatio = .98f, stiffness = 900f)
    val Glide = spring<Float>(dampingRatio = .82f, stiffness = 420f)
    val PreciseGlide = spring<Float>(dampingRatio = .98f, stiffness = 460f)
    const val PageEnter = 290
    const val PageExit = 215
    const val PlayerEnter = 350
    const val PlayerExit = 280
    const val ReducedFade = 120
}
