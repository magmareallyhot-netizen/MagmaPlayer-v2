package com.magma.player.ui.atmosphere

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.magma.player.ui.theme.LocalMagmaStyle
import androidx.compose.ui.geometry.Rect
import com.magma.player.ui.theme.MagmaStyle
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

internal data class SurfaceWeatherFrame(
    val profile: State<AtmosphereProfile>,
    val clock: WeatherClock,
    val moving: Boolean,
    val strength: Float,
)

internal val LocalWeatherSurface = staticCompositionLocalOf<SurfaceWeatherFrame?> { null }

internal data class SurfaceDrop(val x: Float, val phase: Float, val size: Float, val pace: Float)

internal fun surfaceDrops(seed: String, count: Int): List<SurfaceDrop> {
    val random = Random(seed.hashCode())
    return List(count) { index ->
        val side = if (index % 2 == 0) .033f else .967f
        SurfaceDrop(side + (random.nextFloat() - .5f) * .044f, random.nextFloat(),
            random.nextFloat(), .14f + random.nextFloat() * .28f)
    }
}

internal fun SurfaceDrop.position(time: Double, width: Float, height: Float, wind: Float): Offset {
    val progress = cycle(time * pace + phase)
    val lean = wind.coerceIn(-1f, 1f) * progress * width * .022f
    return Offset((width * x + lean).coerceIn(0f, width), progress * height)
}

private data class WeatherTouch(val position: Offset, val at: Double)

@Composable
internal fun Modifier.weatherSurface(seed: String, detailed: Boolean = false): Modifier {
    val weather = LocalWeatherSurface.current ?: return this
    val glass = LocalMagmaStyle.current == MagmaStyle.LIQUID_GLASS
    val tilt = LocalMagmaTilt.current
    val contact = remember(seed) { mutableStateOf<WeatherTouch?>(null) }
    val drops = remember(seed, detailed) { surfaceDrops(seed, if (detailed) 10 else 4) }
    val interaction = if (detailed && weather.moving) Modifier.pointerInput(weather, seed) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            contact.value = WeatherTouch(down.position, weather.clock.seconds)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val point = event.changes.firstOrNull { it.id == down.id }
                if (point?.pressed == true && weather.profile.value.fog > .05f) {
                    contact.value = WeatherTouch(point.position, weather.clock.seconds)
                }
            } while (event.changes.any { it.pressed })
        }
    } else Modifier

    return this.then(interaction).drawWithCache {
        val width = size.width
        val height = size.height
        val edge = (if (detailed) 8.dp.toPx() else 4.dp.toPx()).coerceAtMost(height * .18f)
        val snowEdge = Path().apply {
            moveTo(0f, 0f)
            lineTo(width, 0f)
            for (i in 12 downTo 0) lineTo(width * i / 12f, edge * (.42f + .27f * drops[i % drops.size].size))
            close()
        }
        val fogFilm = Brush.verticalGradient(
            0f to Color(0xFFB7CFDF), .68f to Color(0x233E5166), 1f to Color.Transparent,
            endY = (edge * 1.65f).coerceAtLeast(.5f),
        )

        val band = width * .32f
        val highlight = Brush.horizontalGradient(
            listOf(Color.Transparent, Color(0xFFC7DBFF), Color.Transparent),
            startX = width * .5f - band, endX = (width * .5f + band).coerceAtLeast(1f),
        )
        val wipeMask = Path()
        val snow = Color(0xFFE9F4FD)
        val water = Color(0xFFC5DAEF)
        onDrawWithContent {
            drawContent()
            val sky = weather.profile.value
            val strength = weather.strength
            val animated = maxOf(sky.rain, sky.drizzle, sky.snow, sky.fog, sky.storm) > .005f
            if (!animated && sky.light <= .005f) return@onDrawWithContent
            // Reading the clock redraws this surface on every tick: only do it while something moves.
            val time = if (animated && weather.moving) weather.clock.seconds else 0.0
            val touch = contact.value
            val age = touch?.let { (time - it.at).toFloat() } ?: 99f
            val frost = sky.snow * strength
            if (frost > .01f) {
                val release = if (weather.moving && age in 0f..1f) 1f - age else 0f
                if (glass) drawPath(snowEdge, snow, alpha = frost * (.66f - release * .30f))
                else drawRect(snow, size = Size(width, edge * .36f), alpha = frost * .66f)
                if (release > .01f && touch != null) {
                    repeat(5) { i ->
                        val drop = drops[i % drops.size]
                        val x = touch.position.x + (i - 2) * edge * (1f + age) + sky.wind.x * age * edge * 2f
                        val y = edge + age * age * height * (.40f + drop.size * .26f)
                        if (glass) drawCircle(snow, edge * (.17f + drop.size * .21f), Offset(x, y), frost * release)
                        else drawRect(snow, topLeft = Offset(x, y), size = Size(edge * .4f, edge * .32f),
                            alpha = frost * release)
                    }
                }
            }
            if (sky.fog * strength > .01f) {
                val amount = sky.fog * strength * if (glass) .66f else .41f
                val radius = if (touch != null && weather.moving && age in 0f..2.6f)
                    (1f - age / 2.6f) * edge * 9f else 0f
                if (radius > 1f && touch != null) {
                    wipeMask.rewind()
                    wipeMask.addOval(androidx.compose.ui.geometry.Rect(touch.position, radius))
                    clipPath(wipeMask, ClipOp.Difference) {
                        drawRect(fogFilm, size = Size(width, edge * 1.65f), alpha = amount)
                    }
                } else drawRect(fogFilm, size = Size(width, edge * 1.65f), alpha = amount)
            }
            val damp = maxOf(sky.rain, sky.drizzle * .54f) * strength
            if (damp > .012f) {
                for (i in drops.indices) {
                    val drop = drops[i]
                    val point = drop.position(time, width, height, sky.wind.x)
                    val partner = drops[(i + 2) % drops.size].position(time, width, height, sky.wind.x)
                    val joined = abs(point.y - partner.y) < edge * .76f && abs(point.x - partner.x) < edge
                    if (joined && i % 2 == 1) continue
                    val radius = edge * (.22f + drop.size * .25f) * if (joined) 1.43f else 1f
                    val tail = Offset(-sky.wind.x * radius, -radius * (if (detailed) 3.8f else 2f))
                    if (glass) {
                        val highlight = point - Offset(radius * .18f, radius * .23f)
                        drawLine(water, highlight + tail * .77f, highlight, radius * .22f, alpha = damp * .35f)
                        drawCircle(Color(0xFF070F1C), radius * .57f, point, alpha = damp * .39f)
                        drawCircle(water, radius * .24f, highlight, alpha = damp * .72f)
                    } else drawLine(water, point + tail, point, radius * .42f, alpha = damp * .64f)
                    val impact = cycle(time * (.81 + drop.pace) + drop.phase)
                    if (!glass && detailed && weather.moving && impact < .14f) {
                        val t = impact / .14f
                        val splash = Offset(width * drop.phase, edge * .61f)
                        drawLine(water, splash, splash + Offset(edge * t, -edge * t * .58f),
                            edge * .12f, alpha = damp * (1f - t))
                    }
                }
            }
            val flash = if (weather.moving) weatherFlash(time, sky.storm) else 0f
            val clear = sky.light * (1f - maxOf(sky.fog, sky.clouds, damp)).coerceAtLeast(0f)
            val shine = (flash * .8f + clear * .23f) * strength
            if (shine > .01f) {
                clipRect {
                    translate(width * tilt.value.x * .33f, 0f) {
                        drawRect(highlight, size = Size(width, edge * (if (glass) .38f else .24f)), alpha = shine)
                    }
                }
            }
        }
    }
}
