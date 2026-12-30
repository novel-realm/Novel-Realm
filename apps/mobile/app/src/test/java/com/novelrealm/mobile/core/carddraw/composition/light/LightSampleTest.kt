package com.novelrealm.mobile.core.carddraw.composition.light

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightSampleTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun isolatedSpecksDoNotCallForAHeavyVeil() {
        val pixels = IntArray(100) { black }
        pixels[0] = white

        val light = distribution(pixels)

        assertEquals(0.0, light.high, .001)
        assertEquals(0f, opacity(light, white, black), 0f)
    }

    @Test
    fun aBrightPatchBehindLightLettersNeedsAWashEvenIfTheMedianIsDark() {
        val light = distribution(IntArray(100) { if (it < 8) white else black })

        assertEquals(0.0, light.middle, .001)
        assertTrue(opacity(light, white, black) > .5f)
    }

    @Test
    fun darkLettersLiftOnlyADarkGround() {
        assertEquals(0f, opacity(LightSample.solid(white), black, black), 0f)
        assertTrue(opacity(LightSample.solid(black), black, black) in 0.4f..0.5f)
    }
}
