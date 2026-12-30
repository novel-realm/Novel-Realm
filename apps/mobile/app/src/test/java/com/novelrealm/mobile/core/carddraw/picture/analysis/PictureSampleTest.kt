package com.novelrealm.mobile.core.carddraw.picture.analysis

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureSampleTest {
    @Test
    fun weightsTheSameChannelsForIndividualPixelsAndForTheWholeCover() {
        val sample = PictureSample(3, 1, intArrayOf(0xFF0000, 0x00FF00, 0x0000FF))

        assertEquals(76.5f, sample.brightness(0), .001f)
        assertEquals(150.45f, sample.brightness(1), .001f)
        assertEquals(28.05f, sample.brightness(2), .001f)
        assertArrayEquals(floatArrayOf(76.5f, 150.45f, 28.05f), sample.brightness(), .001f)
    }
}
