package com.magma.player.ui.theme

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
internal val LocalDockBackdrop = staticCompositionLocalOf<GraphicsLayer?> { null }

@Composable
internal fun Modifier.magmaSurface(
    shape: Shape = MagmaDesign.shape(LocalMagmaStyle.current),
    sampleAtmosphere: Boolean = false,
    weatherKey: String? = if (sampleAtmosphere) "navigation" else null,
    refract: Boolean = true,
): Modifier {
    val style = LocalMagmaStyle.current
    val isGlass = style == MagmaStyle.LIQUID_GLASS
    val tokens = MagmaDesign.surfaces(style)
    val glass = LocalLiquidGlass.current
    val source = LocalSceneBackdrop.current
    val dockContent = if (sampleAtmosphere) LocalDockBackdrop.current else null
    val drawBackdrop = refract && isGlass && source != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocalView.current.isHardwareAccelerated
    val clipped = clip(shape)
    val body = if (drawBackdrop) {
        val pane = rememberGraphicsLayer()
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
            pane.renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                glassLens(frost, padding, size, corner, glass.bend * 18.dp.toPx(), glass.ember)
            } else {
                BlurEffect(frost, frost, TileMode.Clamp)
            }
            onDrawBehind {
                if (source.size.width > 0) {
                    pane.record(size = captureSize) {
                        translate(padding - position.x, padding - position.y) {
                            drawLayer(source)
                            if (dockContent != null && dockContent.size.width > 0) drawLayer(dockContent)
                        }
                    }
                    clipRect { translate(-padding, -padding) { drawLayer(pane) } }
                }
            }
        }
    } else if (isGlass) clipped.background(Color(0x3D241926)) else clipped.background(tokens.plane)

    val finish = body.drawWithCache {
        val edge = Brush.linearGradient(
            0f to Color(0xFFFFDBB4).copy(alpha = .37f + glass.ember * .23f),
            .26f to Color(0xFFFF9E5E).copy(alpha = .17f + glass.ember * .29f),
            .56f to Color(0xFFFA924E).copy(alpha = .13f),
            .84f to Color(0xFFFF6B24).copy(alpha = .26f + glass.ember * .26f),
            1f to Color(0xFFFFB786).copy(alpha = .39f),
        )
        val stain = Brush.linearGradient(
            listOf(
                Color(0xFFFFA35D).copy(alpha = glass.ember * .16f),
                Color(0xFF18111B).copy(alpha = .18f + glass.opacity * .57f),
                Color(0xFF492017).copy(alpha = .19f + glass.ember * .16f + glass.opacity * .43f),
            ),
            end = Offset(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f)),
        )
        val contrast = Color(0xFF120B14).copy(alpha = .13f + glass.opacity * .35f)
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke((if (isGlass) 1.65.dp else 1.dp).toPx())
        onDrawWithContent {
            if (isGlass) {
                drawRect(stain)
                drawRect(contrast)
            }
            drawContent()
            if (isGlass) drawOutline(outline, brush = edge, style = stroke)
            else drawOutline(outline, color = tokens.rim, style = stroke)
        }
    }
    return if (weatherKey == null) finish else finish.weatherSurface(weatherKey, detailed = true)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun glassLens(frost: Float, inset: Float, size: Size, corner: Float, bend: Float, ember: Float) = try {
    val shader = RuntimeShader(GLASS_LENS)
    shader.setFloatUniform("bounds", size.width, size.height)
    shader.setFloatUniform("inset", inset)
    shader.setFloatUniform("corner", corner)
    shader.setFloatUniform("bend", bend)
    shader.setFloatUniform("ember", ember)
    AndroidRenderEffect.createChainEffect(
        AndroidRenderEffect.createRuntimeShaderEffect(shader, "content"),
        AndroidRenderEffect.createBlurEffect(frost, frost, android.graphics.Shader.TileMode.CLAMP),
    ).asComposeRenderEffect()
} catch (error: IllegalArgumentException) {
    Log.w("MagmaGlass", "Refraction shader unavailable", error)
    BlurEffect(frost, frost, TileMode.Clamp)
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

