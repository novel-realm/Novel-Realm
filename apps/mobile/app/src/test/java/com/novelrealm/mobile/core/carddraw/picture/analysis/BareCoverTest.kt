package com.novelrealm.mobile.core.carddraw.picture.analysis

import com.novelrealm.mobile.core.carddraw.press.CardBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BareCoverTest {
    @Test
    fun findsLightAndDarkTitlesAndStopsOutsideTheLetters() {
        val cover = sample(22..55, 326..341)
        val crop = bareCover(cover)

        assertTrue(crop.top in 0.15f..0.17f)
        assertTrue(crop.bottom in 0.82f..0.85f)
        assertEquals(0f, crop.left)
        assertEquals(1f, crop.right)
    }

    @Test
    fun keepsAnIsolatedEdgeTheCenterAndTheWholeOfAnUncertainPicture() {
        val full = CardBox(0f, 0f, 1f, 1f)

        assertEquals(full, bareCover(sample(62..62, 180..220)))
        assertEquals(full, bareCover(PictureSample(1, 1, intArrayOf(0))))
        assertEquals(full, bareCover(sample(0..383, IntRange.EMPTY)))
    }

    @Test
    fun keepsAtLeastHalfTheHeightBetweenTwoLargeTitles() {
        val crop = bareCover(sample(10..140, 250..366))

        assertTrue(crop.height >= .5f)
        assertTrue(crop.top > 0f || crop.bottom < 1f)
    }

    @Test
    fun reservesTheMiddleEvenWhenPaddingALineFarFromTheEdge() {
        val crop = bareCover(sample(65..151, IntRange.EMPTY))

        assertTrue(crop.top in 0.40f..0.42f)
        assertEquals(1f, crop.bottom)
    }

    private fun sample(light: IntRange, dark: IntRange) = PictureSample(256, 384, IntArray(256 * 384) { index ->
        val stroke = index % 256 % 16 < 5
        val row = index / 256

        when {
            row in light && stroke -> -1
            row in dark && !stroke -> -1
            else -> 0xFF000000.toInt()
        }
    })
}
