package com.magma.player.ui.components

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.magma.player.R
import com.magma.player.audio.BeatEnvelope
import com.magma.player.audio.LocalBeatAnalysis
import com.magma.player.audio.LocalWaveform
import com.magma.player.data.model.Track
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.feedback.LocalMagmaHaptics
import com.magma.player.ui.feedback.TouchFeedback
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.theme.MagmaEmber
import com.magma.player.ui.theme.MagmaOrange
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MagmaWaveform(
    track: Track,
    sampledPositionMs: Long,
    durationMs: Long,
    scrubbing: Float?,
    positionNow: () -> Long,
    playing: Boolean,
    onChange: (Float) -> Unit,
    onSeek: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val identity = Triple(track.uri, track.dateModified, track.sizeBytes)
    val motion = LocalMagmaMotion.current
    val positionReader by rememberUpdatedState(positionNow)
    val head = remember(identity) { mutableLongStateOf(sampledPositionMs) }
    var amplitudes by remember(identity) { mutableStateOf<FloatArray?>(null) }
    var beats by remember(identity) { mutableStateOf<BeatEnvelope?>(null) }
    LaunchedEffect(identity, lifecycle, motion) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (amplitudes == null) amplitudes = LocalWaveform.read(context, Uri.parse(track.uri), track.dateModified)
            if (motion) LocalBeatAnalysis.read(context, track).collect { beats = it }
        }
    }
    LaunchedEffect(identity, lifecycle, motion, playing) {
        if (motion && playing) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var last = 0L
                while (true) withFrameNanos { frame ->
                    if (frame - last >= 30_000_000L) {
                        head.longValue = positionReader()
                        last = frame
                    }
                }
            }
        }
    }
    val onsetGain by animateFloatAsState(if (playing && motion && scrubbing == null) 1f else 0f,
        animationSpec = if (motion) tween(150) else snap(), label = "Beat gain")
    val shapeGain by animateFloatAsState(if (amplitudes != null) 1f else 0f,
        animationSpec = if (motion) tween(220) else snap(), label = "Decoded waveform")
    val seekLabel = stringResource(R.string.playback_seek_position)
    val haptics = LocalMagmaHaptics.current
    var lastTick by remember(identity) { mutableIntStateOf(-1) }
    val progress = scrubbing ?: if (durationMs > 0) sampledPositionMs.toFloat() / durationMs else 0f

    Slider(
        value = progress.coerceIn(0f, 1f),
        onValueChange = { value ->
            val tick = (value * 18).toInt()
            if (tick != lastTick) {
                lastTick = tick
                haptics.pulse(TouchFeedback.TICK)
            }
            onChange(value)
        },
        onValueChangeFinished = {
            lastTick = -1
            haptics.pulse(TouchFeedback.CONFIRM)
            onSeek()
        },
        enabled = durationMs > 0,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = seekLabel },
        thumb = { Spacer(Modifier.size(4.dp)) },
        track = {
            Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                if (size.width < 1f) return@Canvas
                val position = if (motion && playing) head.longValue else sampledPositionMs
                val level = scrubbing ?: if (durationMs > 0) position.toFloat() / durationMs else 0f
                val boundary = size.width * level.coerceIn(0f, 1f)
                val count = LocalWaveform.BAR_COUNT
                val step = size.width / count
                val middle = size.height / 2f
                val beat = (beats?.at(position) ?: 0f) * onsetGain
                val fire = Brush.horizontalGradient(listOf(MagmaEmber, MagmaOrange, Color(0xFFFFB373)),
                    endX = size.width)
                val width = (step * .53f).coerceAtLeast(1f)
                for (i in 0 until count) {
                    val x = (i + .5f) * step
                    val measured = amplitudes?.getOrNull(i) ?: .18f
                    val amplitude = .18f + (measured - .18f) * shapeGain
                    val near = (1f - abs(x - boundary) / (step * 12f)).coerceAtLeast(0f)
                    val pulse = beat * (.18f + .82f * near * near)
                    val bar = size.height * (.10f + amplitude * .70f + pulse * .21f).coerceAtMost(.96f)
                    val from = Offset(x, middle - bar * .5f)
                    val to = Offset(x, middle + bar * .5f)
                    if (x + width * .5f > boundary) {
                        drawLine(MagmaDesign.WaveformUnplayed, from, to, width, StrokeCap.Round)
                    }
                    if (x - width * .5f < boundary) {
                        if (pulse > .04f) drawLine(MagmaOrange, from, to, width * (1f + pulse),
                            StrokeCap.Round, alpha = pulse * .34f)
                        if (x + width * .5f <= boundary) drawLine(fire, from, to, width, StrokeCap.Round)
                        else clipRect(right = boundary) { drawLine(fire, from, to, width, StrokeCap.Round) }
                    }
                }
                if (boundary > 1f && boundary < size.width - 1f) {
                    val half = size.height * (.18f + beat * .15f)
                    drawLine(Color(0xFFFFBB8F), Offset(boundary, middle - half), Offset(boundary, middle + half),
                        strokeWidth = (width * .53f).coerceAtLeast(1f), cap = StrokeCap.Round, alpha = .66f + beat * .29f)
                }
            }
        },
    )
}

