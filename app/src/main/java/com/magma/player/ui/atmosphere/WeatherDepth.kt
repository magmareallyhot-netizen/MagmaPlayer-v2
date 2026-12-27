package com.magma.player.ui.atmosphere

import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import android.graphics.BitmapShader
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal val LocalWeatherColliders = staticCompositionLocalOf<WeatherColliders?> { null }

internal class WeatherColliders {
    val rows = LinkedHashMap<Any, Rect>()
}

@Composable
internal fun Modifier.weatherLandingSurface(key: String): Modifier {
    val colliders = LocalWeatherColliders.current ?: return this
    val token = remember(key) { Any() }
    DisposableEffect(colliders, token) { onDispose { colliders.rows.remove(token) } }
    return onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInRoot()
        if (bounds.width > 2f && bounds.height > 2f &&
            abs(bounds.top - coordinates.positionInRoot().y) < 2f) {
            colliders.rows[token] = bounds
        } else {
            colliders.rows.remove(token)
        }
    }
}

internal class NearWeather(private val solarLayer: GraphicsLayer) {
    init {
        solarLayer.compositingStrategy = CompositingStrategy.Offscreen
    }

    private val solarShader by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createSolarShader() else null
    }
    private val clouds by lazy { foregroundCloudTexture() }
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(0xFF111827.toInt(), PorterDuff.Mode.SRC_IN)
    }
    private val matrix = Matrix()
    private val sun = RadialGradient(
        0f, 0f, 1f, intArrayOf(0x99FFD497.toInt(), 0x41FF9A4E, 0x00FF873F),
        floatArrayOf(0f, .29f, 1f), Shader.TileMode.CLAMP,
    )
    private val ray = Path()

    fun draw(scope: DrawScope, sky: AtmosphereProfile, clock: WeatherClock, time: Double, shift: Offset, low: Boolean) =
        with(scope) {
            val light = sky.directSun
            if (light > .015f) {
                if (sky.clouds > .05f) cloudShadow(sky, clock, time, shift)
                illuminate(light, sky, time, shift, low)
            }

            if (sky.clouds <= .12f) return@with
            val drift = if (time > 0) clock.windX else 0.0
            val layer = clouds
            drawIntoCanvas { target ->
                val canvas = target.nativeCanvas
                val count = if (low) 1 else 2
                for (i in 0 until count) {
                    val span = size.width * (1.43f + i * .38f)
                    val height = size.height * (.32f + i * .075f)
                    val wind = cycle(.16 + i * .36 + time * (.028 + i * .010) + drift * (.037 + i * .018))
                    val x = wind * span + shift.x * size.width * (1f + i * .46f)
                    val y = size.height * (.27f + i * .34f + shift.y * (1f + i * .22f))
                    matrix.setScale(span / layer.width, height / layer.height)
                    matrix.postTranslate(x, y)
                    layer.shader.setLocalMatrix(matrix)
                    cloudPaint.shader = layer.shader
                    val density = ((sky.clouds - .12f) / .88f).coerceIn(0f, 1f)
                    cloudPaint.alpha = ((if (i == 0) 157f else 111f) * density +
                        weatherFlash(time, sky.storm) * 22).toInt().coerceIn(0, 255)
                    canvas.drawRect(0f, y, size.width, y + height, cloudPaint)
                }
            }
        }

    private fun DrawScope.cloudShadow(sky: AtmosphereProfile, clock: WeatherClock, time: Double, shift: Offset) {
        val layer = clouds
        val span = size.width * 1.92f
        val band = size.height * .57f
        val drift = if (time == 0.0) 0.0 else clock.windX
        val offset = cycle(.22 + time * .008 + drift * .022)
        val y = size.height * (.36f + shift.y * .56f)
        matrix.setScale(span / layer.width, band / layer.height)
        matrix.postSkew(-.19f, 0f)
        matrix.postTranslate(size.width * (-.22f + shift.x) + offset * span, y)
        layer.shader.setLocalMatrix(matrix)
        shadePaint.shader = layer.shader
        shadePaint.alpha = ((sky.clouds * .82f).coerceIn(.08f, .32f) * 255f).toInt()
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, y, size.width, y + band, shadePaint) }
    }

    private fun DrawScope.illuminate(light: Float, sky: AtmosphereProfile, time: Double, shift: Offset, low: Boolean) {
        val origin = Offset(
            size.width * (sky.sunX + shift.x * .22f),
            size.height * (SUN_Y + (1f - sky.sun.coerceIn(0f, 1f)) * .017f + shift.y * .11f),
        )
        val range = size.height * 1.24f + size.width * .32f
        val radius = size.minDimension * .77f
        matrix.setScale(radius, radius)
        matrix.postTranslate(origin.x, origin.y)
        sun.setLocalMatrix(matrix)
        lightPaint.shader = sun
        lightPaint.alpha = (light * 79).toInt().coerceIn(0, 255)
        drawIntoCanvas { it.nativeCanvas.drawCircle(origin.x, origin.y, radius, lightPaint) }
        if (!low) {
            val hardware = drawContext.canvas.nativeCanvas.isHardwareAccelerated
            if (hardware && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                solarShader?.let { shader ->
                    // The beams have no fine detail: a quarter of the resolution costs a sixteenth of the pixels.
                    val raster = IntSize((size.width / 4f).toInt().coerceAtLeast(1), (size.height / 4f).toInt().coerceAtLeast(1))
                    val scaleX = size.width / raster.width
                    val scaleY = size.height / raster.height
                    shader.setFloatUniform("origin", origin.x / scaleX, origin.y / scaleY)
                    shader.setFloatUniform("distanceScale", (range / scaleX).coerceAtLeast(1f))
                    shader.setFloatUniform("energy", light)
                    shader.setFloatUniform("motionPhase", cycle(time / 165.0) * (2 * PI).toFloat())
                    lightPaint.shader = shader
                    lightPaint.alpha = 255
                    solarLayer.record(size = raster) {
                        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, lightPaint) }
                    }
                    scale(scaleX, scaleY, pivot = Offset.Zero) { drawLayer(solarLayer) }
                    return
                }
            }
        }
        val glow = Brush.radialGradient(
            0f to Color(0xFFFFE6B9), .23f to Color(0xCCFFAF55), .68f to Color(0x34FF872F), 1f to Color.Transparent,
            center = origin, radius = range.coerceAtLeast(1f),
        )
        val count = 6
        repeat(count) { index ->
            val theta = (index * (2 * PI / count) + .13).toFloat()
            val drift = sin((time * .031 + index * 1.71).toFloat()) * .075f
            val width = .025f + (index % 4) * .013f
            repeat(6) { softness ->
                val spread = width * (.64f + softness * .38f)
                val left = theta + drift - spread
                val right = theta + drift + spread
                ray.rewind()
                ray.moveTo(origin.x, origin.y)
                ray.lineTo(origin.x + cos(left) * range, origin.y + sin(left) * range)
                ray.lineTo(origin.x + cos(right) * range, origin.y + sin(right) * range)
                ray.close()
                drawPath(ray, glow, alpha = light * (.055f - softness * .0075f))
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createSolarShader(): RuntimeShader? = try {
    RuntimeShader(
        """
        uniform float2 origin;
        uniform float distanceScale;
        uniform float energy;
        uniform float motionPhase;

        float shaft(float2 vector, float2 direction, float width) {
            return exp(-max(0.0, 1.0 - dot(vector, direction)) * (2.0 / (width * width)));
        }

        half4 main(float2 p) {
            float2 q = p - origin;
            float radius = length(q) / distanceScale;
            float2 direction = normalize(q + float2(0.0001));
            float drift = sin(motionPhase) * 0.078;
            float2 left = float2(direction.x + direction.y * drift, direction.y - direction.x * drift)
                        * inversesqrt(1.0 + drift * drift);
            float2 right = direction * 2.0 - left;
            float spread = 0.73 + 0.44 * smoothstep(0.0, 0.50, radius);
            float rays = 0.67 * shaft(left, float2(0.9131, 0.4078), 0.072 * spread)
                       + 0.88 * shaft(right, float2(0.6137, 0.7895), 0.12 * spread)
                       + 0.96 * shaft(direction, float2(-0.1090, 0.9940), 0.086 * spread)
                       + 0.72 * shaft(right, float2(-0.7374, 0.6755), 0.17 * spread)
                       + 0.53 * shaft(left, float2(-0.9900, 0.1411), 0.115 * spread)
                       + 0.34 * shaft(right, float2(-0.8244, -0.5663), 0.14 * spread);
            float texture = 0.89 + 0.11 * sin(dot(direction, float2(29.0, -31.0)) + radius * 9.0 - motionPhase);
            float shape = smoothstep(0.0, 0.016, radius) * exp(-radius * 1.8);
            float corona = exp(-radius * 21.0) * 0.21;
            float alpha = energy * clamp(rays * texture * shape * 0.43 + corona, 0.0, 0.48);
            half3 color = mix(half3(1.0, 0.89, 0.63), half3(1.0, 0.48, 0.20), half(smoothstep(0.03, 0.71, radius)));
            return half4(color * half(alpha), half(alpha));
        }
        """.trimIndent(),
    )
} catch (error: IllegalArgumentException) {
    Log.w("MagmaSky", "Solar shafts shader unavailable", error)
    null
}

internal data class CloudFilm(val shader: BitmapShader, val width: Int, val height: Int)

internal class ScreenPrecipitation(private val colliders: WeatherColliders) {
    private val random = Random(2998)
    private val drops = List(48) { Falling(it % 3 == 0) }
    private var lastTime = -1.0
    private var lastSize = Size.Zero

    private class Falling(val snow: Boolean) {
        var point = Offset.Zero
        var pace = 1f
        var phase = 0f
        var radius = 1f
        var impactAge = -1f
        var row: Any? = null
        var hitX = 0f
    }

    private fun reset(drop: Falling, width: Float, height: Float, scatter: Boolean) {
        drop.pace = .57f + random.nextFloat() * .69f
        drop.phase = random.nextFloat()
        drop.radius = .67f + random.nextFloat() * 1.25f
        val y = if (scatter) random.nextFloat() * height else -random.nextFloat() * height * .32f
        drop.point = Offset(random.nextFloat() * width, y)
        drop.impactAge = -1f
        drop.row = null
    }

    fun draw(
        scope: DrawScope, sky: AtmosphereProfile, now: Double, moving: Boolean, low: Boolean, origin: Offset,
    ) = with(scope) {
        val rain = maxOf(sky.rain, sky.drizzle * .66f)
        if (rain <= .008f && sky.snow <= .008f) {
            lastTime = -1.0
            return@with
        }
        val init = lastTime < 0 || lastSize != size
        val dt = if (init || !moving) 0f else (now - lastTime).toFloat().coerceIn(0f, .065f)
        lastTime = now
        lastSize = size
        val width = size.width
        val height = size.height
        val unit = 1.dp.toPx()
        val capacity = if (low) 24 else drops.size
        for (index in 0 until capacity) {
            val drop = drops[index]
            if (init) reset(drop, width, height, true)
            val amount = if (drop.snow) sky.snow else rain
            val visibility = (amount * 1.65f - (index.toFloat() / capacity) * .69f).coerceIn(0f, .90f)
            if (visibility <= .01f) continue
            if (drop.impactAge >= 0f) {
                drop.impactAge += dt
                val row = colliders.rows[drop.row]
                if (drop.impactAge > (if (drop.snow) 1.1f else .39f) || row == null) {
                    reset(drop, width, height, false)
                } else {
                    val landing = Offset(row.left + row.width * drop.hitX, row.top) - origin
                    impact(landing, drop, unit, visibility, sky.wind.x)
                }
                continue
            }

            val previous = drop.point
            val speed = if (drop.snow) .11f else .86f
            val sway = if (drop.snow) sin((now * 4 + drop.phase * 17).toFloat()) * .078f else .009f
            val delta = Offset((sky.wind.x * .16f + sway) * width, speed * height * drop.pace) * dt
            var point = previous + delta
            if (point.y > height + unit * 15 || point.x < -unit * 12 || point.x > width + unit * 12) {
                reset(drop, width, height, false)
                point = drop.point
            }
            if (moving && point.y > previous.y && index % 4 != 0) {
                var contactY = Float.POSITIVE_INFINITY
                var contact: Any? = null
                for ((key, row) in colliders.rows) {
                    val surfaceY = row.top - origin.y + unit * 2f
                    if (surfaceY >= contactY || surfaceY < previous.y || surfaceY > point.y) continue
                    val percent = (surfaceY - previous.y) / (point.y - previous.y)
                    val x = previous.x + delta.x * percent + origin.x
                    if (x > row.left + unit * 9f && x < row.right - unit * 9f) {
                        contactY = surfaceY
                        drop.hitX = (x - row.left) / row.width
                        contact = key
                    }
                }
                if (contact != null) {
                    drop.row = contact
                    drop.impactAge = 0f
                    continue
                }
            }
            drop.point = point
            val radius = unit * drop.radius
            if (drop.snow) {
                val flip = .69f + .31f * abs(sin((now * 2 + drop.phase * 7).toFloat()))
                drawCircle(Color(0xFFC4DDFF), radius * 2.85f, point, visibility * .19f)
                drawOval(Color(0xFFF7FCFF), point - Offset(radius * 1.65f, radius),
                    Size(radius * 3.3f, radius * 2f * flip), visibility)
            } else {
                val length = radius * (7f + drop.pace * 15f)
                val tail = point - Offset(length * (sky.wind.x * .23f + .026f), length)
                val motionBlur = Brush.linearGradient(
                    0f to Color.Transparent, .63f to Color(0x808EAEC1), 1f to Color(0xD6E4EFF5),
                    start = tail, end = point,
                )
                drawLine(Color(0xFF151E2B), tail.lerpTo(point, .48f) + Offset(radius * .40f, 0f),
                    point + Offset(radius * .40f, 0f), radius * .88f, StrokeCap.Round, alpha = visibility * .28f)
                drawLine(motionBlur, tail, point, radius * .46f, StrokeCap.Round, alpha = visibility * .72f)
            }
        }
    }

    private fun Offset.lerpTo(end: Offset, fraction: Float) = this + (end - this) * fraction

    private fun DrawScope.impact(landing: Offset, drop: Falling, unit: Float, opacity: Float, wind: Float) {
        val age = drop.impactAge
        val alpha = opacity * (1f - age / (if (drop.snow) 1.1f else .39f)).coerceIn(0f, 1f)
        val center = landing + Offset(0f, 2f * unit)
        if (!drop.snow) {
            val width = unit * (2f + age * 48f)
            val band = Size(width, unit * (1.5f + age * 4f))
            val ripple = center - Offset(width * .5f, unit * .80f)
            drawOval(Color(0xFF0B121C), ripple + Offset(0f, .43f * unit), band,
                alpha * .59f, style = Stroke(unit * .73f))
            drawOval(Color(0xFFE0EDF2), ripple, band, alpha * .66f, style = Stroke(unit * .48f))
        } else {
            drawOval(Color(0xFFEAF6FF), center - Offset(unit * 2f, unit), Size(4f * unit, 2f * unit), alpha)
        }
        val t = (age / if (drop.snow) .48f else .39f).coerceIn(0f, 1f)
        repeat(if (drop.snow) 3 else 5) { index ->
            val direction = index.toFloat() - if (drop.snow) 1f else 2f
            val offset = cycle(drop.phase * 9.0 + index * .618) - .5f
            val lift = t * (1f - t) * ((if (drop.snow) 32f else 45f) + offset * 31f)
            val p = center + Offset((direction * (9f + offset * 5f) + wind * 5f) * unit * t, -lift * unit)
            drawCircle(Color(0xFFE7F8FF), unit * (1.17f - .62f * t + offset * .43f), p, alpha * (1f - t))
        }
    }
}

