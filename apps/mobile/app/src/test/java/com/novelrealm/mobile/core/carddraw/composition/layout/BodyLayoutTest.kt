package com.novelrealm.mobile.core.carddraw.composition.layout

import android.graphics.Color
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Lettering
import com.novelrealm.mobile.core.carddraw.type.setting.Passage
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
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

private const val MAT = 44f
private const val LINE = "The sun rose and the last stars faded over the harbour. "

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BodyLayoutTest {
    private val palette = CardPalette(
        Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
    )

    private val pictures by lazy {
        CardPictures(null, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
    }

    @Test
    fun aStyleKeptUnderAnotherNameSetsItsWordsAtTheSizeOfTheOriginal() {
        for (style in CardStyle.entries) {
            for (words in listOf(LINE.trim(), LINE.repeat(6).trim())) {
                assertEquals("$style", size(style.look, words), size(style.look.copy(style = "kept"), words), 0f)
            }
        }
    }

    @Test
    fun wordsDraggedToAnEdgeStopAtTheMat() {
        for (ground in listOf(CardGround.PLAIN, CardGround.COVER)) {
            assertInside(CardLook(ground = ground, frame = CardFrame.MOUNT), pad = 0f)
            assertInside(CardLook(ground = ground, frame = CardFrame.MOUNT, decor = CardDecor.GLASS), pad = 80f)
        }
    }

    @Test
    fun wordsDraggedUpKeepTheAccentsOfTheirCapitalsOnTheCard() {
        for ((frame, edge) in listOf(CardFrame.NONE to 20f, CardFrame.MOUNT to 44f)) {
            val look = CardLook(capitals = true, frame = frame)
            val room = room(CardRecipe(look, moved = CardMoves(textY = -2000)), "\u1EA4y l\u00E0 b\u00E3o.")
            val body = BodyMeasure(room, Passage(room.job))
            val line = BodyLayout(room, body).arrange().lines.first()

            assertEquals("$frame", edge, line.y - body.ascent("\u1EA4Y") * line.size, .01f)
        }
    }

    private fun assertInside(look: CardLook, pad: Float) {
        val start = arrange(CardRecipe(look, moved = CardMoves(textX = -2000, textY = -2000)))
        val end = arrange(CardRecipe(look, moved = CardMoves(textX = 2000, textY = 2000)))

        assertTrue("$look", minOf(start.left, start.top) - pad >= MAT)
        assertTrue("$look", end.right + pad <= CardPress.WIDTH - MAT)
        assertTrue("$look", end.end + pad <= CardRecipe().ratio.height - MAT)
    }

    private fun arrange(recipe: CardRecipe): Lettering {
        val room = room(recipe, LINE.trim())

        return BodyLayout(room, BodyMeasure(room, Passage(room.job))).arrange()
    }

    private fun room(recipe: CardRecipe, words: String) =
        CardRoom(CardJob(recipe, CardSubject(words, "Novel", "Chapter 2"), pictures, CardMode.FULL))

    private fun size(look: CardLook, words: String): Float {
        return CardPress.compose(CardRecipe(look), CardSubject(words, "Novel", "Chapter 2"), pictures).size
    }
}
