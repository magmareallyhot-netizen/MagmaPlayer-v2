package com.magma.player.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatEnvelopeTest {
    @Test
    fun kickOnsetsFollowPcmTimestampsAndReleaseBetweenBeats() {
        val beats = fixture { time ->
            val age = time % .5 - .08
            if (age in 0.0..0.14) (.83 * sin(2 * PI * 75 * age) * exp(-age * 28)).toFloat() else 0f
        }
        for (start in listOf(80L, 580L, 1080L, 1580L)) {
            val peak = (start..start + 64).maxOf(beats::at)
            assertTrue("beat at $start was $peak", peak > .48f)
            assertTrue("pulse should decay after $start", beats.at(start + 300) < .20f)
        }
        assertEquals(0f, beats.at(5000), 0f)
    }

    @Test
    fun silenceAndSteadyTonesDoNotInventRecurringBeats() {
        val silence = fixture { 0f }
        assertEquals(0f, silence.at(850), 0f)
        val drone = fixture { time -> (.22 * sin(2 * PI * 90 * time)).toFloat() }
        assertTrue((750L..1900L step 20).maxOf(drone::at) < .12f)
        assertEquals(0f, drone.at(-1), 0f)
    }

    @Test
    fun envelopeInterpolatesBetweenSamplesAndStopsAtAnalyzedBoundary() {
        val envelope = BeatEnvelope(byteArrayOf(0, 100, -56), 20)
        assertEquals(50 / 255f, envelope.at(10), .001f)
        assertEquals(150 / 255f, envelope.at(30), .001f)
        assertEquals(0f, envelope.at(61), 0f)
    }

    private fun fixture(amplitude: (Double) -> Float): BeatEnvelope {
        val rate = 2400
        val analysis = BeatAccumulator(2000)
        analysis.sampleRate(rate)
        repeat(rate * 2) { frame ->
            analysis.sample(frame * 1_000_000L / rate, amplitude(frame / rate.toDouble()))
        }
        return analysis.snapshot(complete = true)
    }
}

