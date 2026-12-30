package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.composition.layout.BodyLayout
import com.novelrealm.mobile.core.carddraw.composition.layout.CardJob
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Passage
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SENTENCE = "Listen to them, the children of the night. What music they make!"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GroundLayerTest {
    @Test
    fun theBookStandsInsideTheFrameOfItsCard() {
        for (ratio in CardRatio.entries) {
            for (frame in listOf(CardFrame.LINE, CardFrame.ENGRAVED)) {
                for (decor in listOf(CardDecor.NONE, CardDecor.GLASS)) {
                    val look = CardStyle.BOOK.look.copy(frame = frame, decor = decor)
                    val layer = layer(CardRecipe(look, ratio))
                    val book = requireNotNull(layer.book)
                    val label = "$ratio $frame $decor: $book in ${layer.frame}"

                    assertTrue(label, book.bottom < layer.frame.bottom)
                    assertTrue(label, book.top > layer.text.end)
                    assertTrue(label, book.width > MINIMUM_BOOK)
                }
            }
        }
    }

    private fun layer(recipe: CardRecipe): GroundLayer {
        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val fonts = ForgeFonts(RuntimeEnvironment.getApplication().assets)
        val pictures = CardPictures(createBitmap(200, 300), palette, fonts)
        val job = CardJob(recipe, CardSubject(SENTENCE, "Dracula", "Chapter 24"), pictures, CardMode.FULL)
        val room = CardRoom(job)

        return GroundLayer(room, BodyLayout(room, BodyMeasure(room, Passage(job))).arrange())
    }

    private companion object {
        const val MINIMUM_BOOK = 150f
    }
}
