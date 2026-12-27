package com.novelrealm.mobile.core.ui.image

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.set
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SIDE = 4

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class SoftenedBitmapTest {

    /** A square of [background] whose first pixel is [mark]. */
    private fun picture(background: Int, mark: Int): Bitmap = createBitmap(SIDE, SIDE).apply {
        eraseColor(background)
        set(0, 0, mark)
    }

    @Test
    fun anAlmostWhitePictureComesDownAndKeepsItsDarkPixels() {
        val softened = picture(Color.WHITE, mark = Color.BLUE).softenedIfLight()

        assertEquals(Color.rgb(168, 168, 168), softened[1, 1])
        assertEquals(Color.BLUE, softened[0, 0])
    }

    @Test
    fun aPictureThatIsNotLightAsAWholeKeepsEvenItsWhitePixels() {
        val dark = picture(Color.DKGRAY, mark = Color.WHITE)

        assertSame(dark, dark.softenedIfLight())
    }
}
