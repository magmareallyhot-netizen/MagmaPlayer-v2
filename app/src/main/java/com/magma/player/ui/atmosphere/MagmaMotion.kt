package com.magma.player.ui.atmosphere

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Surface
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import com.magma.player.ui.theme.LocalMagmaStyle
import com.magma.player.ui.theme.MagmaMotionTokens
import com.magma.player.ui.theme.MagmaStyle
import androidx.compose.foundation.clickable
import com.magma.player.ui.feedback.tactileClick
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlin.math.abs

internal val LocalMagmaMotion = staticCompositionLocalOf { true }
internal val LocalMagmaTilt = staticCompositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }

@Composable
internal fun systemMotionAllowed(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { enabled = ValueAnimator.areAnimatorsEnabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

@Composable
internal fun rememberMagmaTilt(active: Boolean, intensity: Float): State<Offset> {
    val context = LocalContext.current
    val view = LocalView.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(active, intensity, context, view) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            private var origin: Offset? = null
            private var filtered = Offset.Zero
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val current = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> Offset(-y, x)
                    Surface.ROTATION_180 -> Offset(-x, -y)
                    Surface.ROTATION_270 -> Offset(y, -x)
                    else -> Offset(x, y)
                }
                val start = origin ?: current.also { origin = it }
                val difference = (current - start) / 4f
                val target = Offset(difference.x.coerceIn(-1f, 1f), difference.y.coerceIn(-1f, 1f)) * intensity
                filtered += (target - filtered) * .12f
                if (abs(filtered.x - tilt.value.x) + abs(filtered.y - tilt.value.y) > .003f) tilt.value = filtered
            }
        }
        if (active && intensity > 0f && sensor != null) {
            sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensors?.unregisterListener(listener)
            tilt.value = Offset.Zero
        }
    }
    return tilt
}

@Composable
internal fun Modifier.magmaPress(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = LocalMagmaMotion.current
    val glass = LocalMagmaStyle.current == MagmaStyle.LIQUID_GLASS
    var contact by remember { mutableStateOf<PressInteraction.Press?>(null) }
    LaunchedEffect(source, glass, motion) {
        contact = null
        if (!glass || !motion) return@LaunchedEffect
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> contact = event
                is PressInteraction.Release -> if (contact == event.press) contact = null
                is PressInteraction.Cancel -> if (contact == event.press) contact = null
            }
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (pressed && motion) if (glass) .975f else .985f else 1f,
        animationSpec = when {
            !motion -> snap()
            glass -> MagmaMotionTokens.Press
            else -> MagmaMotionTokens.PrecisePress
        },
        label = "Press feedback",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.drawWithContent {
        drawContent()
        val center = contact?.pressPosition
        if (center != null && center != Offset.Unspecified) {
            val halo = Brush.radialGradient(listOf(Color.White.copy(alpha = .14f), Color.Transparent),
                center = center, radius = (size.minDimension * .75f).coerceAtLeast(1f))
            clipRect { drawRect(halo) }
        }
    }.clickable(interactionSource = source, indication = ripple(), onClick = tactileClick(onClick))
}

@Composable
internal fun Modifier.artworkDepth(strong: Boolean = false): Modifier {
    val tilt = LocalMagmaTilt.current
    val amount = if (strong) 1f else .26f
    return graphicsLayer {
        translationX = tilt.value.x * 4.dp.toPx() * amount
        translationY = tilt.value.y * 4.dp.toPx() * amount
        rotationY = tilt.value.x * 7f * amount
        rotationX = -tilt.value.y * 7f * amount
        cameraDistance = 32.dp.toPx()
    }
}
