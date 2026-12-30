package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 1080
private const val HEIGHT = 1350
private const val STRIPE = 10f

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HandwritingTest {
    private val fonts by lazy { ForgeFonts(RuntimeEnvironment.getApplication().assets) }

    @Test
    fun aNoteWrittenAcrossLightAndDarkIsWhite() {
        assertTrue(writtenInWhite(dark = 4))
    }

    @Test
    fun aNoteOnALightPictureWithAFewDarkLinesIsDark() {
        assertFalse(writtenInWhite(dark = 1))
    }

    private fun writtenInWhite(dark: Int): Boolean {
        val without = words(dark, note = "")
        val with = words(dark, note = "Quite a thought")
        val written = with.indices.filter { with[it] != without[it] && Color.alpha(with[it]) == 255 }

        assertTrue(written.size > 500)

        return written.count { with[it] == Color.WHITE } > written.size / 2
    }

    /** The words of a card on a rose picture that has [dark] black tenths in every stripe. */
    private fun words(dark: Int, note: String): IntArray {
        val cover = createBitmap(200, 250).apply { eraseColor(0xFFE0A0A0.toInt()) }
        val canvas = Canvas(cover)
        val paint = Paint().apply { color = Color.BLACK }

        repeat(20) { canvas.drawRect(it * STRIPE, 0f, it * STRIPE + dark, 250f, paint) }

        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val look = CardLook(ground = CardGround.COVER, decor = CardDecor.STRIPS)
        val recipe = CardRecipe(look, credits = CardCredits(note = note))
        val subject = CardSubject("A short line.", "Lost Novel", "Chapter 2")
        val target = createBitmap(WIDTH, HEIGHT)
        val pixels = IntArray(WIDTH * HEIGHT)

        CardPress.compose(recipe, subject, CardPictures(cover, palette, fonts)).draw(Canvas(target), CardPart.WORDS)
        target.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)

        return pixels
    }
}
