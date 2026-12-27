package com.magma.player.ui.components

import org.junit.Assert.*
import org.junit.Test

class VinylKinematicsTest {
    @Test fun acceleratesWrapsAndCoastsWithoutResettingAngle() {
        val record = VinylKinematics()
        record.step(200.0, .016)
        assertTrue(record.velocity in 0.0..200.0)
        repeat(240) { record.step(200.0, .016) }
        assertEquals(200.0, record.velocity, .1)
        val before = record.angle
        record.step(0.0, .016)
        assertTrue((record.angle - before + 360.0) % 360.0 in 0.0..3.2)
        repeat(220) { record.step(0.0, .016) }
        assertEquals(0.0, record.velocity, .1)
        val stopped = record.angle
        record.step(0.0, .016)
        assertEquals(stopped, record.angle, .001)
    }
}
