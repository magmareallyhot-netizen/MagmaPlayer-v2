package com.magma.player.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ReferenceEqPresetTest {
    private val rock = ReferenceEqPreset("vlc:rock", "Rock",
        listOf(8.0, 4.8, -5.6, -8.0, -3.2, 4.0, 8.8, 11.2, 11.2, 11.2))

    @Test
    fun copiesOriginalGainAtSourceCentersAndRespectsDeviceLimits() {
        assertEquals(listOf(800, 480, -560, -800, -320, 400, 880, 1120, 1120, 1120),
            rock.levels(listOf(60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000), -1500, 1500))
        assertEquals(listOf(600, -600, 600), rock.levels(listOf(30, 600, 19000), -600, 600))
    }

    @Test
    fun interpolatesAtLogMidpointAndIgnoresInvalidRows() {
        val lines = sequenceOf("# header", "bad,Invalid,0,1.0", "valid,Test,5,0,1,2,3,4,8,7,6,5,4")
        val curve = ReferenceEqPreset.parse(lines).single()
        assertEquals("vlc:valid", curve.id)
        assertEquals(600.0, curve.levels(listOf(1732), -1500, 1500).single().toDouble(), 1.0)
    }
}

