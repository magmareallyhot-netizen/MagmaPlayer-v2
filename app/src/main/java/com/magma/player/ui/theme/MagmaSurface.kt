package com.magma.player.ui.theme

import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.sqrt
import androidx.compose.ui.graphics.compositeOver
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.magma.player.ui.atmosphere.weatherSurface
import kotlin.math.ceil

internal val LocalSceneBackdrop = staticCompositionLocalOf<GraphicsLayer?> { null }
/** Reads the state that animates the scene, so glass panes redraw together with it. */
internal val LocalSceneFrame = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * [refract] bends the scene behind the pane. It costs GPU time per pixel: keep it for small panes, not whole cards.
 * [fill] is a plate under the content; use it instead of a separate background, which would be one more full layer.
 */
@Composable
internal fun Modifier.magmaSurface(
    shape: Shape = MagmaDesign.shape(LocalMagmaStyle.current),
    sampleAtmosphere: Boolean = false,
    weatherKey: String? = if (sampleAtmosphere) "navigation" else null,
    refract: Boolean = true,
    fill: Color = Color.Transparent,
): Modifier {
    val style = LocalMagmaStyle.current
    val isGlass = style == MagmaStyle.LIQUID_GLASS
    val tokens = MagmaDesign.surfaces(style)
    val glass = LocalLiquidGlass.current
    val source = LocalSceneBackdrop.current
    val sceneFrame = LocalSceneFrame.current
    val drawBackdrop = refract && isGlass && source != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocalView.current.isHardwareAccelerated
    val clipped = clip(shape)
    val body = if (drawBackdrop) {
        val pane = rememberGraphicsLayer()
        val lens = rememberGraphicsLayer()
        var position by remember { mutableStateOf(Offset.Zero) }
        clipped.onGloballyPositioned { position = it.positionInRoot() }.drawWithCache {
            val padding = 28.dp.toPx()
            val frost = .15.dp.toPx() + glass.frost * 5.dp.toPx()
            val corner = (shape.createOutline(size, layoutDirection, this) as? Outline.Rounded)
                ?.roundRect?.topLeftCornerRadius?.x ?: 0f
            val captureSize = IntSize(
                ceil(size.width + padding * 2f).toInt().coerceAtLeast(1),
                ceil(size.height + padding * 2f).toInt().coerceAtLeast(1),
            )
            val blur = PaneBlur(frost)
            val blurSize = IntSize(ceil(captureSize.width * blur.scale).toInt(), ceil(captureSize.height * blur.scale).toInt())
            pane.renderEffect = BlurEffect(blur.radius, blur.radius, TileMode.Clamp)
            lens.renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                glassLens(padding, size, corner, glass.bend * 18.dp.toPx(), glass.ember)
            } else null
            onDrawBehind {
                sceneFrame()
                if (source.size.width > 0) {
                    pane.record(size = blurSize) {
                        scale(blur.scale, blur.scale, Offset.Zero) {
                            translate(padding - position.x, padding - position.y) { drawLayer(source) }
                        }
                    }
                    lens.record(size = captureSize) {
                        scale(1f / blur.scale, 1f / blur.scale, Offset.Zero) { drawLayer(pane) }
                    }
                    clipRect { translate(-padding, -padding) { drawLayer(lens) } }
                }
            }
        }
    } else if (isGlass && !refract) clipped else clipped.background(tokens.plane).background(if (isGlass) Color.Transparent else fill)

    val finish = body.drawWithCache {
        val edge = Brush.linearGradient(
            0f to Color(0xFFFFDBB4).copy(alpha = .37f + glass.ember * .23f),
            .26f to Color(0xFFFF9E5E).copy(alpha = .17f + glass.ember * .29f),
            .56f to Color(0xFFFA924E).copy(alpha = .13f),
            .84f to Color(0xFFFF6B24).copy(alpha = .26f + glass.ember * .26f),
            1f to Color(0xFFFFB786).copy(alpha = .39f),
        )
        val base = if (refract) Color.Transparent else Color(0x3D241926)
        val contrast = Color(0xFF120B14).copy(alpha = .13f + glass.opacity * .35f)
        // Base, stain, contrast and fill lie on top of each other: mixing the colours here saves drawing each one.
        val stain = Brush.linearGradient(
            listOf(
                Color(0xFFFFA35D).copy(alpha = glass.ember * .16f),
                Color(0xFF18111B).copy(alpha = .18f + glass.opacity * .57f),
                Color(0xFF492017).copy(alpha = .19f + glass.ember * .16f + glass.opacity * .43f),
            ).map { fill.compositeOver(contrast.compositeOver(it.compositeOver(base))) },
            end = Offset(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f)),
        )
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke((if (isGlass) 1.65.dp else 1.dp).toPx())
        onDrawWithContent {
            if (isGlass) drawRect(stain)
            drawContent()
            if (isGlass) drawOutline(outline, brush = edge, style = stroke)
            else drawOutline(outline, color = tokens.rim, style = stroke)
        }
    }
    return if (weatherKey == null) finish else finish.weatherSurface(weatherKey, detailed = true)
}

/**
 * Blurring at half size costs a quarter of the pixels and looks the same, because a blurred picture has no fine detail.
 * Halving and stretching soften a little by themselves, so that part is taken off the radius.
 * Almost clear glass keeps full size: there the detail is still visible.
 */
internal class PaneBlur(frost: Float) {
    private val sigma = SIGMA_PER_RADIUS * frost + .5f // how Android turns a radius into blur strength
    val scale = if (sigma >= 2f) .5f else 1f
    val radius = if (scale == 1f) frost
        else ((sqrt(sigma * sigma - .92f) * scale - .5f) / SIGMA_PER_RADIUS).coerceAtLeast(.1f)

    private companion object {
        const val SIGMA_PER_RADIUS = .57735f
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun glassLens(inset: Float, size: Size, corner: Float, bend: Float, ember: Float) = try {
    val shader = RuntimeShader(GLASS_LENS)
    shader.setFloatUniform("bounds", size.width, size.height)
    shader.setFloatUniform("inset", inset)
    shader.setFloatUniform("corner", corner)
    shader.setFloatUniform("bend", bend)
    shader.setFloatUniform("ember", ember)
    AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
} catch (error: IllegalArgumentException) {
    Log.w("MagmaGlass", "Refraction shader unavailable", error)
    null
}

private const val GLASS_LENS = """
uniform shader content;
uniform float2 bounds;
uniform float inset;
uniform float corner;
uniform float bend;
uniform float ember;

float surface(float2 p, float2 halfExtent) {
    float2 q = abs(p) - halfExtent + corner;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - corner;
}

half4 main(float2 p) {
    float2 halfExtent = bounds * 0.5;
    float2 q = p - float2(inset) - halfExtent;
    float d = surface(q, halfExtent);
    float2 n = normalize(float2(surface(q + float2(0.6, 0), halfExtent) - d,
                                surface(q + float2(0, 0.6), halfExtent) - d) + 0.0001);
    float bevel = exp(-abs(d) / max(2.0, bend * 0.70));
    float2 offset = -n * bend * bevel + q * (bend / max(150.0, bounds.x * 2.8));
    half4 primary = content.eval(p + offset);
    half r = content.eval(p + offset * 1.13).r;
    half b = content.eval(p + offset * 0.87).b;
    float reflection = 0.29 + 0.71 * pow(abs(dot(n, float2(-0.49, -0.87))), 3.0);
    float rim = exp(-abs(d + 1.6) / 2.1) * reflection;
    float caustic = exp(-abs(d + 5.5) / max(2.0, bend * 0.30)) * bevel;
    half3 tint = half3(1.0, 0.40, 0.14);
    half3 highlights = tint * half(ember * (rim * 0.39 + caustic * 0.15));
    return half4(clamp(half3(r, primary.g, b) + highlights, 0.0, 1.0), primary.a);
}
"""

