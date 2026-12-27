package com.magma.player.ui.atmosphere

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class WeatherClockTest {
    @Test fun animationWrapsInBothDirections() {
        assertEquals(.25f, cycle(32_000.25), .00001f)
        assertEquals(.75f, cycle(-.25), .00001f)
        assertEquals(31.99f, cycle(-.01, 32.0), .00001f)
        assertEquals(0f, cycle(32.0, 32.0), .00001f)
    }

    @Test fun lightningHasIsolatedPeaksAndRespectsOff() {
        var starts = 0
        var lastStart = -20f
        var lit = false
        for (frame in 0..(5 * 60 * 120)) {
            val time = frame / 120.0
            val flash = weatherFlash(time, 1f)
            assertTrue(flash in 0f..1f)
            assertEquals(0f, weatherFlash(time, 0f))
            if (!lit && flash > 0f) {
                assertTrue(time - lastStart >= 1.0)
                starts++
                lastStart = time.toFloat()
            }
            lit = flash > 0f
        }
        assertTrue(starts > 10)
    }

    @Test fun clockIntegratesWindWithoutTeleportingWhenDirectionChanges() {
        val clock = WeatherClock()
        clock.advance(1.0, 1f, AtmosphereProfile(wind = Offset(1f, 0f)), 1f)
        assertEquals(1.0, clock.windX, .00001)
        assertTrue(clock.scroll > .9f)
        clock.advance(.25, 1f, AtmosphereProfile(wind = Offset(-1f, 1f)), 0f)
        assertEquals(.75, clock.windX, .00001)
        assertEquals(.25, clock.windY, .00001)
        assertEquals(1.25, clock.seconds, .00001)
    }
}
