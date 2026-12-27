package com.magma.player.ui.components

import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.magma.player.ui.feedback.LocalMagmaHaptics
import com.magma.player.ui.feedback.TouchFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.magma.player.R
import com.magma.player.data.model.Track
import com.magma.player.player.TurntablePhase
import com.magma.player.player.TurntablePlayback
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.atmosphere.LocalMagmaTilt
import com.magma.player.ui.theme.MagmaEmber
import com.magma.player.ui.theme.MagmaMotionTokens
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedVinylLabel(
    identity: String,
    shared: SharedTransitionScope?,
    visibility: AnimatedVisibilityScope?,
): Modifier {
    if (shared == null || visibility == null || !LocalMagmaMotion.current) return this
    return with(shared) {
        this@sharedVinylLabel.sharedBounds(
            rememberSharedContentState("vinyl-label:$identity"),
            visibility,
        )
    }
}

private data class Artwork(val track: Track, val entry: Long?)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun VinylTurntable(
    track: Track,
    entry: Long?,
    playback: TurntablePlayback,
    progress: Float,
    slow: Boolean,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    shared: SharedTransitionScope? = null,
    visibility: AnimatedVisibilityScope? = null,
    artworkKey: String? = null,
) {
    val motion = LocalMagmaMotion.current
    val deviceTilt = LocalMagmaTilt.current
    val haptic = LocalMagmaHaptics.current
    val artwork = remember(track, entry) { Artwork(track, entry) }
    var previousEntry by remember { mutableStateOf(entry) }
    var changing by remember { mutableStateOf(false) }
    var direction by remember { mutableIntStateOf(1) }
    val phase = playback.phase(changing)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)

    LaunchedEffect(entry, motion) {
        if (entry != previousEntry) {
            previousEntry = entry
            changing = motion
            if (motion) delay(265)
        }
        changing = false
    }

    val turn = remember { VinylKinematics() }
    var angle by remember { mutableFloatStateOf(0f) }
    val target = when (phase) {
        TurntablePhase.PLAYING, TurntablePhase.STARTING -> if (slow) 30.0 else 200.0
        TurntablePhase.BUFFERING -> if (slow) 8.0 else 37.0
        else -> 0.0
    }
    LaunchedEffect(target, motion, resumed) {
        if (!motion || !resumed) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (target > 0.0 || turn.velocity > .25) {
            withFrameNanos { now ->
                angle = turn.step(target, (now - last) / 1e9)
                last = now
            }
        }
    }

    val needleIn = phase == TurntablePhase.PLAYING || phase == TurntablePhase.STARTING
    val engagement by animateFloatAsState(
        if (needleIn) 1f else 0f, tween(if (motion) if (needleIn) 170 else 165 else 0),
        label = "Arm engagement",
    )
    val groove by animateFloatAsState(progress.coerceIn(0f, 1f),
        tween(if (motion && !changing) 390 else 0), label = "Groove position")

    val onTap by rememberUpdatedState {
        haptic.pulse()
        onToggle()
    }
    val next by rememberUpdatedState { haptic.pulse(TouchFeedback.CONFIRM); onNext() }
    val previous by rememberUpdatedState { haptic.pulse(TouchFeedback.CONFIRM); onPrevious() }
    val scope = rememberCoroutineScope()
    val returnToCenter = remember { Animatable(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var slide by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<Job?>(null) }
    val playLabel = stringResource(if (playback.offersPause) R.string.pause else R.string.play)
    val recordLabel = stringResource(R.string.vinyl_record, track.title)
    val nextLabel = stringResource(R.string.next)
    val previousLabel = stringResource(R.string.previous)

    Box(
        modifier.aspectRatio(1f)
            .semantics {
                contentDescription = recordLabel
                role = Role.Button
                onClick(playLabel) { onTap(); true }
                customActions = listOf(
                    CustomAccessibilityAction(nextLabel) { next(); true },
                    CustomAccessibilityAction(previousLabel) { previous(); true },
                )
            }
            .onKeyEvent {
                if (it.type == KeyEventType.KeyUp && (it.key == Key.Enter || it.key == Key.Spacebar)) {
                    onTap()
                    true
                } else false
            }
            .focusable()
            .pointerInput(motion) {
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        val slop = viewConfiguration.touchSlop
                        val mode = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val point = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull -1
                                if (point.isConsumed) return@withTimeoutOrNull -1
                                if (!point.pressed) {
                                    onTap()
                                    return@withTimeoutOrNull -1
                                }
                                val delta = point.position - down.position
                                tracker.addPosition(point.uptimeMillis, point.position)
                                if (abs(delta.y) > slop && abs(delta.y) > abs(delta.x)) return@withTimeoutOrNull -1
                                if (abs(delta.x) > slop * 1.15f) {
                                    point.consume()
                                    return@withTimeoutOrNull 1
                                }
                            }
                            @Suppress("UNREACHABLE_CODE")
                            -1
                        } ?: if (motion) 2 else -1
                        if (mode < 0) return@awaitEachGesture
                        settle?.cancel()
                        slide = 0f
                        dragX = 0f
                        dragY = 0f
                        dragging = true
                        held = mode == 2
                        if (held) haptic.pulse(TouchFeedback.HOLD)
                        var deltaX = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val point = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (point.isConsumed) break
                            tracker.addPosition(point.uptimeMillis, point.position)
                            deltaX = point.position.x - down.position.x
                            if (!point.pressed) {
                                point.consume()
                                if (mode == 1) {
                                    val velocity = tracker.calculateVelocity().x
                                    val skip = abs(deltaX) > size.width * .20f ||
                                        (abs(deltaX) > 24.dp.toPx() && abs(velocity) > 780.dp.toPx())
                                    if (skip) {
                                        direction = if (deltaX < 0f) 1 else -1
                                        if (deltaX < 0f) next() else previous()
                                        slide = 0f
                                    }
                                }
                                break
                            }
                            if (mode == 2) {
                                dragX = (deltaX / size.width).coerceIn(-.65f, .65f)
                                dragY = ((point.position.y - down.position.y) / size.height).coerceIn(-.65f, .65f)
                            } else slide = (deltaX * .36f).coerceIn(-size.width * .19f, size.width * .19f)
                            point.consume()
                        }
                        dragging = false
                        held = false
                        settle = scope.launch {
                            returnToCenter.snapTo(1f)
                            returnToCenter.animateTo(0f, MagmaMotionTokens.Glide)
                        }
                    }
                } finally {
                    dragging = false
                    held = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val multiplier = if (dragging) 1f else returnToCenter.value
            translationX = if (motion) slide * multiplier else 0f
            rotationX = if (motion) -dragY * multiplier * 25f + deviceTilt.value.y * 3f else 0f
            rotationY = if (motion) dragX * multiplier * 25f + deviceTilt.value.x * 3f else 0f
            cameraDistance = 48.dp.toPx()
        }) {
            AnimatedContent(
                artwork,
                transitionSpec = {
                    val duration = if (motion) 290 else 0
                    (fadeIn(tween(duration)) + slideInHorizontally(tween(duration)) { if (motion) direction * it / 6 else 0 })
                        .togetherWith(fadeOut(tween(duration)) + slideOutHorizontally(tween(duration)) { if (motion) -direction * it / 6 else 0 })
                },
                modifier = Modifier.fillMaxSize(),
                label = "Vinyl change",
            ) { model ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // Static grooves: draw them once and let the GPU reuse the picture.
                    RecordPlate(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen })
                    Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = angle }) {
                        val radius = size.minDimension
                        repeat(17) { index ->
                            val theta = index * .369599f
                            val distance = radius * (.26f + (index % 5) * .028f)
                            val p = center + Offset(cos(theta) * distance, sin(theta) * distance)
                            drawCircle(Color(0x44AAC0D7), radius * .0024f, p)
                        }
                    }
                    Box(Modifier.fillMaxWidth(.46f).aspectRatio(1f)
                        .sharedVinylLabel(artworkKey?.takeIf { it == "source:${model.track.uri}" }
                            ?: model.entry?.toString() ?: model.track.uri, shared, visibility)) {
                        AlbumArt(
                            uri = model.track.albumArtUri, identity = model.track.uri,
                            modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = angle },
                            cornerRadius = 0.dp,
                            shapeOverride = CircleShape,
                        )
                    }
                    // Reflection and spindle stay fixed relative to the platter.
                    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
                        val radius = size.minDimension * .327f
                        val shine = Brush.sweepGradient(listOf(Color.Transparent, Color(0x288B9CBC),
                            Color.Transparent, Color(0x33C9A97E), Color.Transparent), center = Offset(size.width / 2f, size.height / 2f))
                        onDrawBehind {
                            drawCircle(shine, radius, style = Stroke(size.minDimension * .22f))
                            drawCircle(Color(0xFF171623), radius = size.minDimension * .018f)
                            drawCircle(Color(0xFFD8CCBB), radius = size.minDimension * .0105f)
                        }
                    }) {}
                }
            }
            Tonearm(Modifier.fillMaxSize(), engagement = { if (held) engagement * .74f else engagement },
                groove = { groove })
        }
    }
}

@Composable
private fun RecordPlate(modifier: Modifier) {
    Box(modifier.drawWithCache {
        val r = size.minDimension
        val light = Brush.radialGradient(listOf(Color(0x33EE6D2E), Color.Transparent),
            center = Offset(size.width / 2f, size.height / 2f), radius = (r * .51f).coerceAtLeast(1f))
        val rim = Brush.linearGradient(listOf(Color(0xFF877566), Color(0xFF292731), Color(0xFF696778)))
        val disc = Brush.radialGradient(listOf(Color(0xFF252633), Color(0xFF17161D), Color(0xFF0A090D)),
            center = Offset(size.width / 2f, size.height / 2f), radius = (r * .45f).coerceAtLeast(1f))
        onDrawBehind {
            drawCircle(light, r * .50f)
            drawCircle(Color(0xCE020204), r * .462f, center + Offset(0f, r * .018f))
            drawCircle(rim, r * .455f)
            drawCircle(disc, r * .439f)
            repeat(44) { i ->
                val radius = r * (.234f + i * .00458f + (i % 3) * .00042f)
                drawCircle(if (i % 4 == 0) Color(0x275D6279) else Color(0x153F4254),
                    radius, style = Stroke((r * .0012f).coerceAtLeast(.34f)))
            }
            drawCircle(Color(0x5543404A), r * .434f, style = Stroke((r * .0017f).coerceAtLeast(.5f)))
        }
    })
}

@Composable
private fun Tonearm(modifier: Modifier, engagement: () -> Float, groove: () -> Float) {
    Canvas(modifier) {
        val d = size.minDimension
        val pivot = Offset(size.width * .824f, size.height * .174f)
        val contact = engagement()
        val end = Offset(pivot.x + d * .007f, pivot.y + d * .52f)
        val angle = -8f + contact * (26f + groove().coerceIn(0f, 1f) * 14f)
        drawCircle(Color(0xB2050409), d * .067f, pivot + Offset(d * .009f, d * .017f))
        drawCircle(Color(0xFF4E4851), d * .057f, pivot)
        drawCircle(Color(0xFF18161E), d * .045f, pivot)
        rotate(angle, pivot) {
            val shadow = Offset(d * (.010f + (1f - contact) * .025f), d * .014f)
            val elbow = Offset(pivot.x + d * .075f, pivot.y + d * .39f)
            val cap = pivot - Offset(d * .012f, d * .067f)
            drawLine(Color(0x86010003), pivot + shadow, elbow + shadow, d * .035f, StrokeCap.Round)
            drawLine(Color(0x86010003), elbow + shadow, end + shadow, d * .029f, StrokeCap.Round)
            drawLine(Color(0xFF817981), cap, pivot, d * .034f, StrokeCap.Round)
            drawCircle(Color(0xFFADA199), d * .027f, cap)
            drawLine(Color(0xFF555563), pivot, elbow, d * .019f, StrokeCap.Round)
            drawLine(Color(0xFFC9BDC2), pivot, elbow, d * .009f, StrokeCap.Round)
            drawLine(Color(0xFF9C949D), elbow, end, d * .012f, StrokeCap.Round)
            val headshell = Path().apply {
                moveTo(end.x - d * .029f, end.y - d * .018f)
                lineTo(end.x + d * .018f, end.y - d * .008f)
                lineTo(end.x - d * .007f, end.y + d * .028f)
                lineTo(end.x - d * .041f, end.y + d * .014f)
                close()
            }
            drawPath(headshell, Color(0xFFB7A698))
            drawCircle(MagmaEmber, d * .0057f, Offset(end.x - d * .027f, end.y + d * .027f))
            drawCircle(Color(0xFF514950), d * .031f, pivot)
            drawCircle(Color(0xFFAEA3AB), d * .015f, pivot)
        }
    }
}
