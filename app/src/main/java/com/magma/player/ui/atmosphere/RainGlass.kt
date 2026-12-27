package com.magma.player.ui.atmosphere

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun Modifier.rainGlass(
    atmosphere: State<AtmosphereProfile>,
    clock: WeatherClock,
    strength: Float,
    moving: Boolean,
    reduced: Boolean,
): Modifier {
    if (strength == 0f || !LocalView.current.isHardwareAccelerated) return this
    val scene = rememberGraphicsLayer()
    val wet = remember { WetGlass() }
    return drawWithCache {
        scene.compositingStrategy = CompositingStrategy.Offscreen
        onDrawWithContent {
            val sky = atmosphere.value
            val water = maxOf(sky.rain, sky.drizzle * .54f) * strength
            if (water <= .025f || size.minDimension < 8f) {
                drawContent()
            } else {
                scene.record { this@onDrawWithContent.drawContent() }
                drawLayer(scene)
                wet.draw(this, scene, water, if (moving) clock.seconds else 0.0, reduced)
            }
        }
    }
}

private class WetGlass {
    private data class Runoff(val x: Float, val phase: Float, val speed: Float, val volume: Float, val slant: Float)
    private val random = Random(88021)
    private val runoff = List(24) {
        Runoff(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat() - .5f)
    }
    private val outline = Path()
    private val glint = Path()
    private val trail = Path()

    fun draw(scope: DrawScope, scene: GraphicsLayer, moisture: Float, seconds: Double, reduced: Boolean) = with(scope) {
        val quantity = if (reduced) 9 else runoff.size
        val scale = 1.dp.toPx()
        for (i in 0 until quantity) {
            val stream = runoff[i]
            val visibility = (moisture * 3.15f - i.toFloat() / quantity * .57f).coerceIn(0f, .94f)
            if (visibility <= .01f) continue
            val rolling = i % 4 != 0
            val flow = cycle(stream.phase + seconds * (if (rolling) .071 + stream.speed * .087 else .018))
            val pulse = sin((2 * PI * flow).toFloat())
            val travel = flow - pulse * .087f
            val x = size.width * (.035f + stream.x * .93f) + scale * stream.slant * (8f + flow * 13f) +
                scale * 1.4f * sin((seconds * .46 + stream.phase * 17).toFloat())
            val y = if (rolling) size.height * (travel * 1.11f - .055f) else size.height * (.10f + stream.phase * .82f)
            val p = Offset(x, y)
            val paintIn = minOf(flow * 12f, (1f - flow) * 13f, 1f)
            val alpha = visibility * paintIn
            val r = scale * (.73f + stream.volume * stream.volume * if (rolling) 4.65f else 2.5f)
            val neck = if (rolling) r * (1.38f + stream.speed * 1.25f) else r * .93f

            if (rolling && !reduced && r >= scale * 1.8f) {
                val track = Offset(x - stream.slant * r * 2.1f, y - neck - r * (10f + stream.speed * 13f))
                if (track.y >= 0f) {
                    trail.rewind()
                    trail.moveTo(track.x, track.y)
                    trail.cubicTo(track.x - r * 1.5f, track.y + neck * .8f, x + r * .60f, y - neck * 2.8f, x, y)
                    drawPath(trail, Brush.linearGradient(listOf(Color.Transparent, Color(0x35040911), Color(0x746F8CA3)),
                        start = track, end = p), alpha = alpha, style = Stroke(r * .33f))
                    translate(r * .27f, 0f) {
                        drawPath(trail, Brush.linearGradient(listOf(Color.Transparent, Color(0x28CCDDEC), Color(0x70DCEFFF)),
                            start = track, end = p), alpha = alpha * .79f, style = Stroke(r * .20f))
                    }
                }
            }

            val stretch = stream.slant * r * (if (rolling) 1.1f else .38f)
            outline.rewind()
            outline.moveTo(x + stretch, y - neck)
            outline.cubicTo(x + r * .22f, y - neck * .64f, x + r * 1.16f, y - r * .69f, x + r, y + r * .25f)
            outline.cubicTo(x + r * .88f, y + r * 1.17f, x - r * .91f, y + r * 1.27f, x - r, y + r * .24f)
            outline.cubicTo(x - r * 1.08f, y - r * .56f, x + stretch - r * .48f, y - neck * .5f, x + stretch, y - neck)
            outline.close()
            translate(r * .10f, r * .20f) {
                drawPath(outline, Color(0xFF080B13), alpha = alpha * .43f, style = Stroke(r * .48f))
            }
            clipPath(outline) {
                // Magnify and displace the actual pixels from the rendered screen.
                translate(-r * .26f, r * .36f) {
                    scale(1f + alpha * .39f, 1f + alpha * .57f, p) { drawLayer(scene) }
                }
                val waterTint = Brush.verticalGradient(
                    0f to Color(0xA6071424), .36f to Color(0x17284257), .75f to Color(0x19152839), 1f to Color(0x8AB6D9EF),
                    startY = y - neck, endY = y + r * 1.11f,
                )
                drawPath(outline, waterTint, alpha = alpha)
            }
            drawPath(outline, Color(0xFF0A1422), alpha = alpha * .55f, style = Stroke((r * .17f).coerceAtLeast(.58f)))
            glint.rewind()
            glint.moveTo(x - r * .54f, y - r * .41f)
            glint.quadraticTo(x - r * .27f, y - r * .72f, x + r * .13f, y - r * .65f)
            drawPath(glint, Color(0xFFEBF8FF), alpha = alpha * .91f, style = Stroke((r * .16f).coerceAtLeast(.58f)))
            drawCircle(Color(0xFFDCEDFC), r * .105f, p + Offset(r * .46f, r * .65f), alpha * .72f)
        }
    }
}

