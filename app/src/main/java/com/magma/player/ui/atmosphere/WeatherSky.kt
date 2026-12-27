package com.magma.player.ui.atmosphere

import android.util.Half
import java.nio.ShortBuffer
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlin.math.floor
import kotlin.random.Random

internal interface WeatherSky {
    fun draw(scope: DrawScope, sky: AtmosphereProfile, clock: WeatherClock, time: Double, shift: Offset, flash: Float)
}

internal fun weatherSky(hardware: Boolean, reduced: Boolean, layer: GraphicsLayer): WeatherSky {
    if (hardware && !reduced && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            return ShaderWeatherSky(layer).also {
                if (Log.isLoggable("MagmaSky", Log.DEBUG)) Log.d("MagmaSky", "Renderer: AGSL")
            }
        } catch (error: IllegalArgumentException) {
            Log.w("MagmaSky", "AGSL unavailable, using tiled weather textures", error)
        }
    }
    return CanvasWeatherSky().also {
        if (Log.isLoggable("MagmaSky", Log.DEBUG)) Log.d("MagmaSky", "Renderer: tiled Canvas")
    }
}

internal fun cycle(value: Double, period: Double = 1.0): Float =
    (((value % period) + period) % period).toFloat()

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class ShaderWeatherSky(private val skyLayer: GraphicsLayer) : WeatherSky {
    private val shader = RuntimeShader(SKY_SHADER)
    private val paint = Paint().apply { shader = this@ShaderWeatherSky.shader }

    init {
        skyLayer.compositingStrategy = CompositingStrategy.Offscreen
        shader.setInputBuffer("lattice", noiseLattice())
    }

    override fun draw(scope: DrawScope, sky: AtmosphereProfile, clock: WeatherClock, time: Double, shift: Offset, flash: Float) = with(scope) {
        if (size.width < 1f || size.height < 1f) return@with
        val ratio = minOf(.56f, 480f / size.width)
        val raster = IntSize((size.width * ratio).toInt().coerceAtLeast(1), (size.height * ratio).toInt().coerceAtLeast(1))
        shader.setFloatUniform("resolution", raster.width.toFloat(), raster.height.toFloat())
        shader.setFloatUniform("upperSky", sky.top.red, sky.top.green, sky.top.blue)
        shader.setFloatUniform("lowerSky", sky.horizon.red, sky.horizon.green, sky.horizon.blue)
        shader.setFloatUniform("density", sky.clouds, sky.fog, sky.storm)
        shader.setFloatUniform("light", sky.directSun, sky.sun, flash)
        shader.setFloatUniform("sunX", sky.sunX)
        shader.setFloatUniform("shift", shift.x, shift.y)
        val windX = if (time == 0.0) 0.0 else clock.windX
        val windY = if (time == 0.0) 0.0 else clock.windY
        shader.setFloatUniform("nearDrift",
            cycle(time * .064 + windX * .10, 32.0), cycle(time * .013 + windY * .06, 32.0))
        shader.setFloatUniform("farDrift",
            cycle(time * .032 + windX * .055, 32.0), cycle(time * .008 + windY * .035, 32.0))
        skyLayer.record(size = raster) {
            drawIntoCanvas { target ->
                target.nativeCanvas.drawRect(0f, 0f, raster.width.toFloat(), raster.height.toFloat(), paint)
            }
        }
        scale(size.width / raster.width, size.height / raster.height, pivot = Offset.Zero) { drawLayer(skyLayer) }
    }
}

/**
 * The random grid behind the clouds: each cell also holds its right, lower and diagonal neighbours, so one read
 * replaces four computed random values. The shader blends them, as the GPU's own filter leaves jagged cloud edges.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun noiseLattice(): BitmapShader {
    val random = Random(32)
    val values = FloatArray(NOISE_CELLS * NOISE_CELLS) { random.nextFloat() }
    fun at(x: Int, y: Int) = Half.toHalf(values[y % NOISE_CELLS * NOISE_CELLS + x % NOISE_CELLS])
    val cells = ShortBuffer.allocate(NOISE_CELLS * NOISE_CELLS * 4)
    for (y in 0 until NOISE_CELLS) for (x in 0 until NOISE_CELLS) {
        cells.put(at(x, y)).put(at(x + 1, y)).put(at(x, y + 1)).put(at(x + 1, y + 1))
    }
    cells.rewind()
    val grid = Bitmap.createBitmap(NOISE_CELLS, NOISE_CELLS, Bitmap.Config.RGBA_F16)
    grid.copyPixelsFromBuffer(cells)
    return BitmapShader(grid, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
        filterMode = BitmapShader.FILTER_MODE_NEAREST
    }
}

private const val NOISE_CELLS = 32

private const val SKY_SHADER = """
uniform shader lattice;
uniform float2 resolution;
uniform float3 upperSky;
uniform float3 lowerSky;
uniform float3 density;
uniform float3 light;
uniform float2 shift;
uniform float sunX;
uniform float2 nearDrift;
uniform float2 farDrift;

float hashTile(float2 p) {
    float2 q = mod(p, 32.0);
    return fract(sin(dot(q, float2(127.1, 311.7))) * 43758.5453);
}

float noise(float2 p) {
    float2 cell = floor(p);
    float2 f = fract(p);
    float2 w = f * f * (3.0 - 2.0 * f);
    float4 corners = lattice.eval(mod(cell, 32.0) + 0.5);
    float2 rows = mix(corners.xz, corners.yw, w.x);
    return mix(rows.x, rows.y, w.y);
}

float fbm(float2 p) {
    return 0.52 * noise(p) + 0.26 * noise(p * 2.0 + 5.0)
         + 0.14 * noise(p * 4.0 - 3.0) + 0.08 * noise(p * 8.0 + 8.0);
}

float cloud(float2 p, float cover) {
    float threshold = mix(0.68, 0.26, cover);
    return smoothstep(threshold - 0.07, threshold + 0.18, fbm(p));
}

half4 main(float2 pixel) {
    float2 uv = pixel / resolution;
    float aspect = resolution.x / resolution.y;
    float2 view = float2(uv.x * aspect, uv.y);
    float3 color = mix(upperSky, lowerSky, smoothstep(0.0, 1.0, uv.y));
    float lightStrength = light.x;
    float elevation = light.y;
    if (lightStrength > 0.002 && elevation > -0.07) {
        float2 sun = float2(sunX * aspect, 0.082 + (1.0 - clamp(elevation, 0.0, 1.0)) * 0.017);
        float2 toSun = view - sun - shift * 0.11;
        float r = length(toSun);
        // Farther out the halo is weaker than one step of colour.
        if (r < 0.75) {
            float halo = exp(-r * 9.0) * 0.48;
            float ray = pow(0.5 + 0.5 * cos(atan(toSun.y, toSun.x) * 13.0), 6.0);
            float disk = 1.0 - smoothstep(0.011, 0.023, r);
            color += float3(1.0, 0.71, 0.37) * (disk * 0.55 + halo * (1.0 + ray * 0.15))
                     * lightStrength * (1.0 - density.x * 0.46);
        }
    }

    // Clouds have faded out completely by 0.90.
    if (density.x > 0.001 && uv.y < 0.90) {
        float2 far = view * float2(5.2, 9.1) - farDrift - shift * 3.0;
        float f = cloud(far, density.x * 0.91);
        float2 near = view * float2(3.1, 6.2) - nearDrift - shift * 5.0;
        near += float2(noise(near * 2.0 + 9.0), noise(near * 2.0 - 7.0)) * 0.83;
        float n = cloud(near, density.x);
        float towardLight = n > 0.0 ? cloud(near + float2(0.26, -0.39), density.x) : 0.0;
        float scatter = clamp((n - towardLight) * 1.65 + 0.15, 0.0, 1.0);
        float skyMask = 1.0 - smoothstep(0.48, 0.90, uv.y);
        float3 deep = mix(float3(0.14, 0.18, 0.25), float3(0.072, 0.09, 0.15), density.z);
        float3 lit = mix(float3(0.39, 0.45, 0.54), lowerSky + 0.16, max(0.0, elevation));
        color = mix(color, deep + light.z * float3(0.12, 0.15, 0.27), f * skyMask * density.x * 0.44);
        color = mix(color, mix(deep, lit, scatter * (0.50 + lightStrength * 0.32))
                    + light.z * float3(0.23, 0.26, 0.42), n * skyMask * min(1.0, density.x * 1.28));
    }

    if (density.y > 0.001) {
        float2 bank = view * float2(3.6, 12.0) - farDrift + float2(3.3, 10.1);
        float ground = smoothstep(0.22, 0.82, uv.y);
        float haze = (0.31 + noise(bank) * 0.57) * ground * density.y;
        color = mix(color, float3(0.40, 0.46, 0.54), haze * 0.70);
    }

    float glassSafe = 0.84 + 0.14 * (1.0 - smoothstep(0.20, 0.92, uv.y));
    float grain = (hashTile(pixel + float2(0.35, 0.89)) - 0.5) / 170.0;
    return half4(clamp(color * glassSafe + grain, 0.0, 1.0), 1.0);
}
"""

private class CanvasWeatherSky : WeatherSky {
    private val cloud = BitmapShader(tile(19, .40f, false), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
    private val fog = BitmapShader(tile(41, .30f, true), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val skyPaint = Paint()
    private val matrix = Matrix()
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = RadialGradient(
        0f, 0f, 1f, intArrayOf(0xFFF9C77E.toInt(), 0x7BF4AA6B, 0x00F4AA6B),
        floatArrayOf(0f, .22f, 1f), Shader.TileMode.CLAMP,
    )
    private var gradient: LinearGradient? = null
    private var height = 0f
    private var top = 0
    private var bottom = 0

    override fun draw(scope: DrawScope, sky: AtmosphereProfile, clock: WeatherClock, time: Double, shift: Offset, flash: Float) = with(scope) {
        val skyTop = sky.top.toArgb()
        val skyBottom = sky.horizon.toArgb()
        if (gradient == null || top != skyTop || bottom != skyBottom || height != size.height) {
            top = skyTop
            bottom = skyBottom
            height = size.height
            gradient = LinearGradient(0f, 0f, 0f, height.coerceAtLeast(1f), top, bottom, Shader.TileMode.CLAMP)
        }
        skyPaint.shader = gradient
        drawIntoCanvas { target ->
            val canvas = target.nativeCanvas
            canvas.drawRect(0f, 0f, size.width, size.height, skyPaint)
            if (sky.directSun > .005f) {
                val x = size.width * (sky.sunX + shift.x * .11f)
                val y = size.height * (SUN_Y + (1f - sky.sun.coerceIn(0f, 1f)) * .017f + shift.y * .11f)
                val radius = (size.minDimension * .32f).coerceAtLeast(1f)
                val alpha = sky.directSun
                matrix.setScale(radius, radius)
                matrix.postTranslate(x, y)
                halo.setLocalMatrix(matrix)
                sunPaint.shader = halo
                sunPaint.alpha = (alpha * 143).toInt().coerceIn(0, 255)
                canvas.drawCircle(x, y, radius, sunPaint)
                sunPaint.shader = null
                sunPaint.color = 0xFFF6CE8F.toInt()
                sunPaint.alpha = (alpha * 192).toInt().coerceIn(0, 255)
                canvas.drawCircle(x, y, size.minDimension * .018f, sunPaint)
            }
            fun plane(texture: BitmapShader, scaleX: Float, scaleY: Float, y: Float, end: Float, speed: Double, alpha: Float) {
                val width = size.width * scaleX
                val bandHeight = size.height * (end - y) * scaleY
                val x = cycle(time * speed + if (time == 0.0) 0.0 else clock.windX * .029) * width + shift.x * size.width
                val driftY = kotlin.math.sin(cycle(if (time == 0.0) 0.0 else clock.windY * .019) *
                    (2 * kotlin.math.PI)).toFloat() * bandHeight * .11f
                matrix.setScale(width / TILE_SIZE, bandHeight / TILE_SIZE)
                matrix.postTranslate(x, size.height * y + driftY + shift.y * size.height)
                texture.setLocalMatrix(matrix)
                paint.shader = texture
                paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
                canvas.drawRect(0f, 0f, size.width, size.height, paint)
            }
            if (sky.clouds > .005f) {
                plane(cloud, 1.1f, 1.06f, 0f, .66f, .016, sky.clouds * .58f + flash * .18f)
                plane(cloud, 1.46f, .94f, .01f, .60f, -.024, sky.clouds * .58f + flash * .14f)
            }
            if (sky.fog > .005f) {
                plane(fog, 1.3f, .68f, .37f, 1f, .012, sky.fog * .54f)
            }
        }
    }

    companion object {
        const val TILE_SIZE = 64

        fun tile(seed: Int, threshold: Float, reachesGround: Boolean): Bitmap {
            val random = Random(seed)
            val octaves = listOf(4, 8, 16, 32)
            val lattices = octaves.map { n -> FloatArray(n * n) { random.nextFloat() } }
            fun sample(x: Int, y: Int, size: Int, lattice: FloatArray): Float {
                val sx = x * size.toFloat() / TILE_SIZE
                val sy = y * size.toFloat() / TILE_SIZE
                val x0 = floor(sx).toInt()
                val y0 = floor(sy).toInt()
                val dx = sx - x0
                val dy = sy - y0
                val u = dx * dx * (3 - 2 * dx)
                val v = dy * dy * (3 - 2 * dy)
                fun cell(a: Int, b: Int) = lattice[(b % size) * size + a % size]
                val a = cell(x0, y0) * (1 - u) + cell(x0 + 1, y0) * u
                val b = cell(x0, y0 + 1) * (1 - u) + cell(x0 + 1, y0 + 1) * u
                return a * (1 - v) + b * v
            }
            val weights = floatArrayOf(.53f, .26f, .14f, .07f)
            val pixels = IntArray(TILE_SIZE * TILE_SIZE) { index ->
                val x = index % TILE_SIZE
                val y = index / TILE_SIZE
                var density = 0f
                for (i in octaves.indices) density += weights[i] * sample(x, y, octaves[i], lattices[i])
                fun smooth(fraction: Float): Float {
                    val value = fraction.coerceIn(0f, 1f)
                    return value * value * (3f - 2f * value)
                }
                val level = y / (TILE_SIZE - 1f)
                val entering = smooth(level / if (reachesGround) .36f else .20f)
                val leaving = if (reachesGround) 1f else smooth((1f - level) / .27f)
                val mask = ((density - threshold) / .40f).coerceIn(0f, 1f) * entering * leaving
                val grain = random.nextInt(5)
                ((mask * 200).toInt() shl 24) or ((103 + grain) shl 16) or ((122 + grain) shl 8) or (145 + grain)
            }
            return Bitmap.createBitmap(pixels, TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
        }
    }
}

internal fun foregroundCloudTexture(): CloudFilm {
    val texture = CanvasWeatherSky.tile(71, .31f, false)
    return CloudFilm(BitmapShader(texture, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP),
        texture.width, texture.height)
}