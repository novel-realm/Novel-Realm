package com.novelrealm.mobile.core.carddraw.picture.palette

import com.novelrealm.mobile.core.carddraw.picture.analysis.PictureSample
import com.novelrealm.mobile.core.designsystem.tonal.contrastOf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class PicturePaletteTest {
    @Test
    fun convertsPrimariesAndPaperThroughOklabWithoutChangingChannels() {
        val red = Oklab.from(0xFFFF0000.toInt())

        assertEquals(.627955, red.l, .000001)
        assertEquals(.257683, red.chroma, .000001)
        assertEquals(29.234, red.hue, .001)

        for (color in listOf(0xFF000000, 0xFF00FF00, 0xFF0000FF, 0xFFF0F0E1, 0xFFFFFFFF)) {
            assertEquals(color.toInt(), Oklab.from(color.toInt()).argb())
        }
    }

    @Test
    fun retainsTheTwoHuesAndKeepsPaperAndInkAtTheirOwnLightness() {
        val blue = 0xFF274172.toInt()
        val cyan = 0xFF54ACD3.toInt()
        val colors = picturePalette(PictureSample(8, 1, IntArray(8) { if (it == 0) cyan else blue }))

        assertEquals(blue, colors.key)
        assertEquals(cyan, colors.second)
        assertEquals(.21, Oklab.from(colors.deep).l, .003)
        assertEquals(.34, Oklab.from(colors.mid).l, .003)
        assertEquals(.95, Oklab.from(colors.pale).l, .003)
        assertEquals(.97, Oklab.from(colors.light).l, .003)
        assertEquals(.25, Oklab.from(colors.dark).l, .003)
    }

    @Test
    fun keepsInkReadableOnTheGroundsIncludingWhenTheImageIsEmptyOrGray() {
        for (color in listOf(0, 0xFF000000, 0xFFAAAAAA, 0xFFFFFFFF, 0xFFFF5500, 0xFF00FF00, 0xFF0000FF)) {
            val colors = picturePalette(PictureSample(1, 1, intArrayOf(color.toInt())))

            assertTrue(contrastOf(colors.light, colors.deep) > 12)
            assertTrue(contrastOf(colors.light, colors.mid) > 7)
            assertTrue(contrastOf(colors.dark, colors.pale) > 12)
        }
    }

    @Test
    fun aTransparentBorderDoesNotVoteForEitherHue() {
        val pixel = 0xFF396D41.toInt()
        val solid = picturePalette(PictureSample(1, 1, intArrayOf(pixel)))
        val bordered = picturePalette(PictureSample(3, 1, intArrayOf(0x11FF0000, pixel, 0x77FF8800)))

        assertEquals(solid, bordered)
    }
}
