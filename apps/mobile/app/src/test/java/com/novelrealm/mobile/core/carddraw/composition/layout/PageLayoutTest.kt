package com.novelrealm.mobile.core.carddraw.composition.layout

import android.graphics.Color
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Passage
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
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
class PageLayoutTest {
    @Test
    fun theBlurredPageStopsAtTheMatThatCoversItsEdges() {
        val height = CardRecipe().ratio.height.toFloat()

        assertEquals(CardBox(44f, 44f, WIDTH - 44f, height - 44f), page(CardGround.PLAIN, CardFrame.MOUNT))
        assertEquals(CardBox(66f, 66f, WIDTH - 66f, height - 66f), page(CardGround.COVER, CardFrame.MOUNT))
        assertEquals(CardBox(0f, 0f, WIDTH, height), page(CardGround.PLAIN, CardFrame.LINE))
    }

    @Test
    fun wordsDraggedUpThePageKeepTheirTallestLettersOnThePaper() {
        for ((frame, edge) in listOf(CardFrame.NONE to 20f, CardFrame.MOUNT to 44f)) {
            val recipe = recipe(CardGround.PLAIN, frame).copy(moved = CardMoves(textX = -2000, textY = -2000))
            val room = room(recipe, "\u1EA4y l\u00E0 b\u00E3o.")
            val body = body(room)
            val line = BodyLayout(room, body).arrange().lines.first()

            assertEquals("$frame", edge, line.y - body.ascent("\u1EA4y") * line.size, .01f)
            assertTrue("$frame", line.words.first().x >= edge)
        }
    }

    private fun page(ground: CardGround, frame: CardFrame): CardBox? {
        val room = room(recipe(ground, frame), "A line of light.")

        return BodyLayout(room, body(room)).arrange().page
    }

    private fun recipe(ground: CardGround, frame: CardFrame) =
        CardRecipe(CardStyle.PAGE.look.copy(ground = ground, frame = frame))

    private fun body(room: CardRoom) = BodyMeasure(room, Passage(room.job))

    private fun room(recipe: CardRecipe, words: String): CardRoom {
        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val pictures = CardPictures(null, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))

        return CardRoom(CardJob(recipe, CardSubject(words, "Novel", "Chapter 2"), pictures, CardMode.FULL))
    }
}
