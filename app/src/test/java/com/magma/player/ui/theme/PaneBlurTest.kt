package com.magma.player.ui.theme

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneBlurTest {
    @Test fun halfSizeKeepsTheSameStrength() {
        for (frost in listOf(3f, 4f, 8f, 15f, 20f)) {
            val blur = PaneBlur(frost)
            assertEquals(.5f, blur.scale)
            val onScreen = (.57735f * blur.radius + .5f) / blur.scale
            assertEquals(.57735f * frost + .5f, sqrt(onScreen * onScreen + .92f), .01f)
        }
    }

    @Test fun clearGlassStaysSharp() {
        val blur = PaneBlur(.4f)
        assertEquals(1f, blur.scale)
        assertEquals(.4f, blur.radius)
        assertTrue(PaneBlur(2.6f).radius > 0f)
    }
}
