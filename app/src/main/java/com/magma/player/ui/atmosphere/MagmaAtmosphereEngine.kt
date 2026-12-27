package com.magma.player.ui.atmosphere

import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import androidx.compose.ui.graphics.graphicsLayer
import com.magma.player.ui.theme.LocalSceneFrame
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.magma.player.R
import com.magma.player.ui.theme.LocalSceneBackdrop
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.weather.AtmosphereEffect
import com.magma.player.weather.WeatherUiState
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun AtmosphereScene(
    state: WeatherUiState,
    captureBackdrop: Boolean = false,
    scroll: State<Float>? = null,
    playing: Boolean = false,
    caption: String? = null,
    content: @Composable () -> Unit,
) {
    val settings = state.settings
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val motion = systemMotionAllowed() && !settings.reduceMotion
    val moving = resumed && motion && settings.enabled
    val depth = AtmosphereEffect.DEPTH in settings.effects
    val tilt = rememberMagmaTilt(moving && depth, settings.parallax)
    val sceneTilt = remember { mutableStateOf(Offset.Zero) }
    val clock = remember { WeatherClock() }
    val speed by rememberUpdatedState(settings.speed)
    val scrollInput by rememberUpdatedState(scroll)
    val profile = remember(state.now, state.snapshot, settings) { atmosphereProfile(state) }
    val current = remember { mutableStateOf(profile) }
    val emberBoost = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(profile, motion, resumed) {
        if (motion && resumed) {
            val start = current.value
            animate(0f, 1f, animationSpec = tween(1500)) { level, _ -> current.value = start.blend(profile, level) }
        } else {
            current.value = profile
        }
    }
    LaunchedEffect(playing, motion, resumed, settings.enabled) {
        val target = if (playing && settings.enabled) .31f else 0f
        if (motion && resumed && settings.enabled) {
            animate(emberBoost.floatValue, target, animationSpec = tween(730)) { value, _ -> emberBoost.floatValue = value }
        } else {
            emberBoost.floatValue = target
        }
    }
    LaunchedEffect(moving, settings.reducePerformance) {
        if (!moving) return@LaunchedEffect
        // The backdrop drifts slowly: about 30 fps looks the same and leaves the GPU free for scrolling.
        val budget = if (settings.reducePerformance) 45_000_000L else 30_000_000L
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { frame ->
                if (frame - last >= budget) {
                    val delta = (frame - last).coerceAtMost(70_000_000L) / 1e9
                    sceneTilt.value = tilt.value
                    clock.advance(delta, speed, current.value, scrollInput?.value ?: 0f)
                    last = frame
                }
            }
        }
    }

    val backdrop = if (captureBackdrop) LocalSceneBackdrop.current else null
    val localSurface = remember(current, clock, motion, moving, settings.enabled, settings.surfaceWeather) {
        if (!settings.enabled || settings.surfaceWeather.strength == 0f) null
        else SurfaceWeatherFrame(current, clock, moving, settings.surfaceWeather.strength)
    }
    val colliders = remember { WeatherColliders() }
    val solarLayer = rememberGraphicsLayer()
    val nearWeather = remember(solarLayer) { NearWeather(solarLayer) }
    val veilLayer = rememberGraphicsLayer()
    val moonLayer = rememberGraphicsLayer()
    val woodLayer = rememberGraphicsLayer()
    val leafLayer = rememberGraphicsLayer()
    val scenery = remember(woodLayer, leafLayer, moonLayer) { FujiLandscape(woodLayer, leafLayer, moonLayer) }
    val terrain = ImageBitmap.imageResource(R.drawable.fuji_terrain)
    val season = remember(state.now, state.snapshot, settings.city) {
        groveSeason(state.now, state.snapshot?.zone ?: ZoneId.systemDefault(),
            state.snapshot?.place?.latitude ?: settings.city?.latitude)
    }
    val moonAge = cycle((state.now - 947182440) / (29.53059 * 86_400.0))
    val precipitation = remember(colliders) { ScreenPrecipitation(colliders) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val sceneFrame = remember(clock) { { clock.seconds; current.value; sceneTilt.value; emberBoost.floatValue; Unit } }
    CompositionLocalProvider(
        LocalWeatherSurface provides localSurface,
        LocalSceneFrame provides sceneFrame,
        LocalMagmaMotion provides motion,
        LocalMagmaTilt provides tilt,
        LocalWeatherColliders provides colliders.takeIf { settings.enabled && depth },
    ) {
        val pieces = remember { makeParticles() }
        val low = settings.reducePerformance
        // No background here: the scene is opaque and covers all of it, on top of the window colour.
        Box(Modifier.fillMaxSize().clipToBounds()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .rainGlass(current, clock, if (settings.enabled && depth) settings.surfaceWeather.strength else 0f,
                moving, settings.reducePerformance)) {
            if (settings.enabled) {
                val skyLayer = rememberGraphicsLayer()
                val view = LocalView.current
                val hardware = view.isHardwareAccelerated
                val renderer = remember(hardware, low, skyLayer) { weatherSky(hardware, low, skyLayer) }
                Box(Modifier.matchParentSize().graphicsLayer { }.drawWithCache {
                    val ember = Brush.radialGradient(
                        0f to Color(0xFFFF661C), .37f to Color(0x62CD411E), 1f to Color.Transparent,
                        center = Offset(size.width * .17f, size.height * .95f),
                        radius = (size.width * .85f).coerceAtLeast(1f),
                    )
                     val scrim = Brush.verticalGradient(
                        0f to Color(0x8C040508), .27f to Color(0x80040508),
                        .69f to Color(0x8C06060A), 1f to Color(0xB306060A),
                    )
                    val drawScene: DrawScope.() -> Unit = {
                        val sky = current.value
                        val time = if (motion) clock.seconds else 0.0
                        val shift = sceneTilt.value * .042f - Offset(0f, if (depth && motion) clock.scroll * .024f else 0f)
                        val flash = if (moving) weatherFlash(time, sky.storm) else 0f
                        renderer.draw(this, sky, clock, time, shift, flash)
                        drawStars(pieces, sky, time, shift, low)
                        scenery.moon(this, sky, moonAge.toDouble(), shift)
                        scenery.terrain(this, terrain, sky, season, shift, time, low)
                        scenery.drift(this, sky, season, time, clock.windX, shift, front = false, low)
                        // Sunbeams and near clouds stay behind the interface: over it they washed out the text.
                        // All of them are soft, so they are merged small and cross the full screen only once.
                        drawSoft(veilLayer) {
                            nearWeather.draw(this, sky, clock, time,
                                if (depth) sceneTilt.value * .105f - Offset(0f, if (motion) clock.scroll * .041f else 0f) else Offset.Zero,
                                low)
                            val glow = sky.embers * (.88f + .12f * sin(cycle(time / 7.0) * (2 * PI).toFloat()))
                            drawRect(ember, alpha = (glow + glow * emberBoost.floatValue).coerceIn(0f, 1f))
                            drawRect(scrim, alpha = (.58f + sky.day * .28f + sky.fog * .12f).coerceIn(0f, 1f))
                        }
                        drawParticles(pieces, sky, clock, time, shift, low, foreground = false, depth)
                    }
                    onDrawBehind {
                        if (backdrop == null) drawScene()
                        else {
                            backdrop.record(block = drawScene)
                            drawLayer(backdrop)
                        }
                    }
                })
                if (caption != null) {
                    Text(caption, Modifier.align(Alignment.Center).clearAndSetSemantics {},
                        color = Color.White.copy(alpha = .27f), style = MaterialTheme.typography.displayLarge,
                        textAlign = TextAlign.Center)
                }
            } else {
                Box(Modifier.matchParentSize().drawWithCache {
                    val idle = Brush.linearGradient(listOf(Color(0xFF271C27), MagmaDeep, Color(0xFF301911)))
                    val drawIdle: DrawScope.() -> Unit = { drawRect(idle) }
                    onDrawBehind {
                        if (backdrop == null) drawIdle()
                        else {
                            backdrop.record(block = drawIdle)
                            drawLayer(backdrop)
                        }
                    }
                })
            }
            content()
            if (settings.enabled && depth) {
                Box(Modifier.matchParentSize().graphicsLayer { }.drawWithCache {
                    onDrawBehind {
                        val time = if (motion) clock.seconds else 0.0
                        val sky = current.value
                        val parallax = sceneTilt.value * .105f - Offset(0f, if (motion) clock.scroll * .041f else 0f)
                        drawParticles(pieces, sky, clock, time, parallax, low, foreground = true, depth = true)
                        precipitation.draw(this, sky, time, moving, low, origin)
                        scenery.drift(this, sky, season, time, clock.windX, parallax, front = true, low)
                    }
                })
            }
        }
    }
}

/** Draws [block] at a quarter of the resolution, then stretches it: only for shapes without sharp edges. */
private fun DrawScope.drawSoft(layer: GraphicsLayer, block: DrawScope.() -> Unit) {
    val full = size
    val small = IntSize(ceil(full.width / 4f).toInt().coerceAtLeast(1), ceil(full.height / 4f).toInt().coerceAtLeast(1))
    layer.compositingStrategy = CompositingStrategy.Offscreen
    layer.record(size = small) {
        scale(small.width / full.width, small.height / full.height, Offset.Zero) {
            // The block keeps working in full-size coordinates.
            val previous = drawContext.size
            drawContext.size = full
            block()
            drawContext.size = previous
        }
    }
    scale(full.width / small.width, full.height / small.height, Offset.Zero) { drawLayer(layer) }
}

private data class Particle(val x: Float, val y: Float, val near: Float, val speed: Float)

private fun makeParticles(): List<Particle> {
    val random = Random(621702)
    return List(220) { Particle(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat()) }
}

private fun DrawScope.drawStars(
    pieces: List<Particle>, sky: AtmosphereProfile, time: Double, shift: Offset, low: Boolean,
) {
    val visibility = sky.stars * (1f - sky.clouds * .92f) * (1f - sky.fog * .82f)
    if (visibility <= .01f) return
    val broad = size.minDimension
    repeat(if (low) 12 else 30) { i ->
        val p = pieces[i]
        val phase = cycle(time / (2.1 + p.speed * 4.6) + p.near)
        val twinkle = .51f + .42f * sin(phase * (2 * PI).toFloat())
        drawCircle(Color(0xFFCDDFFF), radius = broad * (.0008f + p.near * .0014f),
            center = Offset(p.x * size.width, p.y * size.height * .65f) + shift * broad * .5f,
            alpha = visibility * twinkle)
    }
}

private fun DrawScope.drawParticles(
    pieces: List<Particle>, sky: AtmosphereProfile, clock: WeatherClock, time: Double, shift: Offset,
    low: Boolean, foreground: Boolean, depth: Boolean,
) {
    val capacity = if (low) 112 else pieces.size
    val broad = size.minDimension
    val windX = if (time == 0.0) 0.0 else clock.windX
    val windY = if (time == 0.0) 0.0 else clock.windY
    val rain = maxOf(sky.rain, sky.drizzle * .74f)
    val fine = sky.drizzle > sky.rain
    for (i in 30 until capacity) {
        val p = pieces[i]
        val near = depth && i % 4 == 0
        if (foreground != near) continue
        val plane = if (near) 1.4f else if (p.near > .44f) 1f else .59f
        val opacity = if (near) .43f else .68f
        val move = shift * (broad * plane)
        val windDrift = windX * (.034 + p.speed * .055) * plane
        if (foreground && i % 5 != 4) continue
        when (i % 5) {
            0, 1, 2 -> {
                val alpha = (rain * 1.18f - p.near * .62f).coerceIn(0f, 1f)
                if (alpha <= 0f) continue
                val x = cycle(p.x + windDrift) * size.width
                val fall = if (fine) .23 else .49
                val y = cycle(p.y + (time * (fall + p.speed * fall) + windY * .047) * plane) * size.height
                val start = Offset(x, y) + move
                val length = broad * (if (fine) .007f + p.speed * .012f else .025f + p.speed * .052f) * plane
                drawLine(Color(0xFFABC7E4), start, start + Offset(length * sky.wind.x * .60f, length),
                    strokeWidth = (broad * (if (fine) .00085f else .00145f) * plane).coerceAtLeast(.65f),
                    cap = StrokeCap.Round, alpha = alpha * opacity)
            }
            3 -> {
                val alpha = (sky.snow * 1.55f - p.near * .56f).coerceIn(0f, 1f)
                if (alpha <= 0f) continue
                val sway = sin(cycle(time * (.13 + p.speed * .16) + p.x) * (2 * PI).toFloat()) * .031
                val x = cycle(p.x + windDrift + sway) * size.width
                val y = cycle(p.y + time * (.06 + p.speed * .13) * plane + windY * .026) * size.height
                val center = Offset(x, y) + move
                val radius = broad * (.0017f + p.speed * .0060f) * plane
                drawCircle(Color(0xFFCFDFF3), radius * 1.72f, center, alpha = alpha * opacity * .24f)
                drawCircle(Color(0xFFF2F7FC), radius, center, alpha = alpha * opacity)
            }
            else -> {
                val alpha = (sky.embers - p.near * .54f).coerceAtLeast(0f)
                if (alpha <= 0f) continue
                val x = cycle(p.x + time * .007 + windDrift) * size.width
                val y = cycle(p.y - time * (.026 + p.speed * .062) * plane) * size.height
                val center = Offset(x, y) + move
                val radius = broad * (.0011f + p.speed * .0033f) * plane
                drawCircle(Color(0xFFFF6D30), radius * 2.1f, center, alpha = alpha * opacity * .24f)
                drawCircle(Color(0xFFFFAD63), radius, center,
                    alpha = alpha * opacity * (.52f + .26f * sin(cycle(time * .28 + p.x) * (2 * PI).toFloat())))
            }
        }
    }
}
