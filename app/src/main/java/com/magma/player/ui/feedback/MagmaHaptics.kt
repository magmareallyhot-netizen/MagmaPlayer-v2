package com.magma.player.ui.feedback

import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

internal enum class TouchFeedback { CLICK, TICK, HOLD, CONFIRM }

internal class MagmaHaptics(private val view: View?) {
    var enabled = true
    private var lastPulse = -1000L

    fun pulse(kind: TouchFeedback = TouchFeedback.CLICK) {
        val target = view ?: return
        val now = SystemClock.uptimeMillis()
        if (!enabled || now - lastPulse < if (kind == TouchFeedback.TICK) 72L else 50L) return
        val effect = when (kind) {
            TouchFeedback.CLICK -> HapticFeedbackConstants.VIRTUAL_KEY
            TouchFeedback.TICK -> HapticFeedbackConstants.CLOCK_TICK
            TouchFeedback.HOLD -> HapticFeedbackConstants.LONG_PRESS
            TouchFeedback.CONFIRM -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
                else HapticFeedbackConstants.VIRTUAL_KEY
        }
        lastPulse = now
        val delivered = target.performHapticFeedback(effect)
        if (Log.isLoggable("MagmaHaptic", Log.DEBUG)) Log.d("MagmaHaptic", "$kind accepted=$delivered")
    }
}

internal val LocalMagmaHaptics = staticCompositionLocalOf { MagmaHaptics(null) }

@Composable
internal fun rememberMagmaHaptics(enabled: Boolean): MagmaHaptics {
    val view = LocalView.current
    val feedback = remember(view) { MagmaHaptics(view) }
    DisposableEffect(view) {
        val original = view.isHapticFeedbackEnabled
        onDispose { view.isHapticFeedbackEnabled = original }
    }
    SideEffect {
        feedback.enabled = enabled
        view.isHapticFeedbackEnabled = enabled
    }
    return feedback
}

@Composable
internal fun tactileClick(action: () -> Unit): () -> Unit {
    val feedback = LocalMagmaHaptics.current
    return { feedback.pulse(); action() }
}

@Composable
internal fun <T> tactileChange(action: (T) -> Unit): (T) -> Unit {
    val feedback = LocalMagmaHaptics.current
    return { value -> feedback.pulse(TouchFeedback.TICK); action(value) }
}

