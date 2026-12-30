package com.novelrealm.mobile.core.carddraw.picture.font

import android.graphics.Paint
import android.graphics.Typeface
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DELTA = 0.01f

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ForgeFontsTest {
    private val fonts = ForgeFonts(RuntimeEnvironment.getApplication().assets)

    @Test
    fun aVoiceIsNamedInTheLettersOfASmallTextAndNotInThoseOfALargeOne() {
        assertEquals(0.9f, fonts.sample(CardVoice.ROMAN).widthOf("Roman") / fonts.large(CardVoice.ROMAN), DELTA)
    }

    @Test
    fun aVoiceThatHasOneCutIsNamedInIt() {
        assertEquals(1f, fonts.sample(CardVoice.MODERN).widthOf("Roman") / fonts.large(CardVoice.MODERN), DELTA)
    }

    private fun ForgeFonts.large(voice: CardVoice): Float =
        voice.style.run { face(voice, weight, italic) }.widthOf("Roman")

    private fun Typeface.widthOf(text: String): Float =
        Paint().also {
            it.typeface = this
            it.textSize = 1000f
        }.measureText(text)
}
