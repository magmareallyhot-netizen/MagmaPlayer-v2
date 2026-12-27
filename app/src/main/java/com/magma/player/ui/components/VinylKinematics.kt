package com.magma.player.ui.components

import kotlin.math.exp

internal class VinylKinematics {
    var angle = 0.0
        private set
    var velocity = 0.0
        private set

    fun step(targetDegreesPerSecond: Double, elapsedSeconds: Double): Float {
        val dt = elapsedSeconds.coerceIn(0.0, .084)
        val timeConstant = if (targetDegreesPerSecond > velocity) .17 else .23
        val decay = exp(-dt / timeConstant)
        val oldVelocity = velocity
        velocity = targetDegreesPerSecond + (oldVelocity - targetDegreesPerSecond) * decay
        angle = (angle + targetDegreesPerSecond * dt +
            (oldVelocity - targetDegreesPerSecond) * timeConstant * (1.0 - decay)) % 360.0
        return angle.toFloat()
    }
}
