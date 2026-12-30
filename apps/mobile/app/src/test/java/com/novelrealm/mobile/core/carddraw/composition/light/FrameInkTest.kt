package com.novelrealm.mobile.core.carddraw.composition.light

import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrameInkTest {
    private val fonts by lazy { ForgeFonts(RuntimeEnvironment.getApplication().assets) }

    @Test
    fun theFrameShowsOnAPictureAsLightAsPaper() {
        for (decor in listOf(CardDecor.NONE, CardDecor.STRIPS, CardDecor.GLASS, CardDecor.PAGE)) {
            val frame = frame(Color.WHITE, decor)

            assertTrue("$decor", contrastRatio(luminanceOf(frame), luminanceOf(Color.WHITE)) > 3)
        }
    }

    @Test
    fun theFrameStaysPaleOnAPictureThatLetsItShow() {
        for (picture in listOf(Color.BLACK, Color.GRAY)) assertEquals(PALE_FRAME, frame(picture, CardDecor.STRIPS))
    }

    @Test
    fun aColourChosenForTheFrameStaysAsChosen() {
        assertEquals(Color.YELLOW, frame(Color.WHITE, CardDecor.STRIPS, CardColor("#FFFF00")))
    }

    private fun frame(picture: Int, decor: CardDecor, color: CardColor = CardColor.AUTO): Int {
        val cover = createBitmap(200, 300).apply { eraseColor(picture) }
        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val look = CardLook(ground = CardGround.COVER, decor = decor, frame = CardFrame.LINE, frameColor = color)
        val subject = CardSubject("A short line.", "Lost Novel", "Chapter 2")

        return CardPress.compose(CardRecipe(look), subject, CardPictures(cover, palette, fonts)).colors.frame
    }
}
