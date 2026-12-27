package com.magma.player.ui.atmosphere

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.setValue
import kotlin.math.exp
import kotlin.math.floor

internal class WeatherClock {
    var seconds by mutableDoubleStateOf(0.0)
        private set
    var windX = 0.0
        private set
    var windY = 0.0
        private set
    var scroll = 0f
        private set

    fun advance(delta: Double, speed: Float, sky: AtmosphereProfile, targetScroll: Float) {
        val step = delta * speed
        windX += step * sky.wind.x
        windY += step * sky.wind.y
        scroll += (targetScroll - scroll) * (1f - exp(-delta * 9.0).toFloat())
        seconds += step
    }
}

internal fun weatherFlash(seconds: Double, storm: Float): Float {
    if (storm <= .005f) return 0f
    val windowSize = 17.0
    val index = floor(seconds / windowSize).toLong()
    val start = windowSize * index + 2.5 + ((index * 67 + 29) % 101) / 101.0 * 11.0
    val age = seconds - start
    if (age !in 0.0..0.55) return 0f
    val rise = (age / .045).coerceIn(0.0, 1.0)
    val tail = (1.0 - age / .55).coerceIn(0.0, 1.0)
    return (storm * rise * tail * tail).toFloat()
}
