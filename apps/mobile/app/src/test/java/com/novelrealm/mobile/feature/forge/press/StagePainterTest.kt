package com.novelrealm.mobile.feature.forge.press

import android.graphics.Typeface
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class StagePainterTest {
    @Test
    fun preparingTheVoicesLoadsOnlyTheFacesThePickerCanShow() {
        val loaded = mutableListOf<CardVoice>()
        val fonts = object : CardFonts by unusedApi() {
            override fun voices(text: String) = listOf(CardVoice.ROMAN)

            override fun sample(voice: CardVoice): Typeface {
                loaded += voice

                return Typeface.DEFAULT
            }
        }

        val limits = fonts.limits("The sea.", covered = false)

        assertEquals(listOf(CardVoice.ROMAN), limits.voices)
        assertEquals(limits.voices, loaded)
    }

    @Test
    fun thePickerOffersExactlyTheVoicesThePressWouldKeep() {
        val fonts = ForgeFonts(RuntimeEnvironment.getApplication().assets)

        for (text in listOf("The sea.", "Tiếng Việt", "ภาษาไทย", "汉字")) {
            val offered = fonts.limits(text, covered = true).voices

            assertEquals(CardVoice.entries.filter { fonts.resolve(it, text) == it }, offered)
        }
    }
}
